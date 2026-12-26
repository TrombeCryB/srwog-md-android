package dev.wie.ps4recomp;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;

/** Main menu. Keep settings and the runtime downloader visible before the first import. */
final class LauncherDeck extends LinearLayout {
    private final StartupActivity a;
    private final LinearLayout menu;
    private final int rowHeight;
    private final boolean tablet;

    LauncherDeck(StartupActivity activity, StartupSession session, boolean ready) {
        super(activity);
        a = activity;
        setGravity(Gravity.CENTER);
        int height = getResources().getConfiguration().screenHeightDp;
        int width = getResources().getConfiguration().screenWidthDp;
        boolean stack = width<550;
        setOrientation(stack ? VERTICAL : HORIZONTAL);
        tablet = height >= 600 && width >= 900;
        rowHeight = dp(Math.max(52,Math.min(tablet ? 86 : 68,(height-68)/5)));
        LinearLayout hero = panel(), right = panel();
        menu = right;
        addView(hero,stack ? new LayoutParams(MATCH_PARENT,WRAP_CONTENT) : new LayoutParams(0,WRAP_CONTENT,0.39f));
        addView(right,stack ? new LayoutParams(MATCH_PARENT,WRAP_CONTENT) : new LayoutParams(0,WRAP_CONTENT,0.61f));
        hero.setPadding(dp(6),0,dp(12),0);
        hero.addView(new LauncherHud.Emblem(a),MATCH_PARENT,dp(Math.max(147,Math.min(tablet ? 322 : 245,height-160))));
        hero.addView(LauncherHud.text(a,ready ? "游戏数据已就绪" : "尚未导入游戏数据",tablet ? 16 : 13,
                ready ? HudTheme.CYAN : HudTheme.TEXT_MUTED),MATCH_PARENT,dp(28));
        Button primary = LauncherHud.button(a,ready ? "开始游戏" : "导入游戏数据",true,v -> a.begin());
        primary.setMaxLines(1);
        primary.setAutoSizeTextTypeUniformWithConfiguration(10,tablet ? 23 : 19,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        primary.setCompoundDrawables(icon(ready ? 9 : 6,HudTheme.GOLD),null,null,null);
        primary.setPadding(dp(14),0,dp(18),0);
        int launchWidth = Math.max(100,Math.min(tablet ? 304 : 252,(int)((width-64)*(stack ? .8f : .36f))));
        hero.addView(primary,dp(launchWidth),dp(tablet ? 68 : 56));
        CheckBox direct = new CheckBox(a);
        direct.setText("下次启动直接进入游戏");
        direct.setTextColor(HudTheme.TEXT_MUTED);
        direct.setButtonDrawable((Drawable)null);
        direct.setCompoundDrawablePadding(dp(7));
        direct.setCompoundDrawables(icon(10,HudTheme.ICE),null,null,null);
        direct.setChecked(session.prefs.getBoolean("directStart",false));
        if (direct.isChecked()) direct.setCompoundDrawables(icon(11,HudTheme.GOLD),null,null,null);
        direct.setOnCheckedChangeListener((v,checked) -> {
            direct.setCompoundDrawables(icon(checked ? 11 : 10,checked ? HudTheme.GOLD : HudTheme.ICE),null,null,null);
            session.prefs.edit().putBoolean("directStart",checked).apply();
        });
        direct.setMaxLines(1);
        direct.setAutoSizeTextTypeUniformWithConfiguration(10,tablet ? 16 : 13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        hero.addView(direct,WRAP_CONTENT,dp(44));

        LinearLayout heading = line(dp(tablet ? 50 : 36));
        TextView title = LauncherHud.text(a,"系统菜单",tablet ? 23 : 19,HudTheme.TEXT);
        title.setTypeface(HudTheme.TYPEFACE_BOLD);
        heading.addView(title);
        View rule = new View(a);
        rule.setBackgroundColor(HudTheme.BORDER_SOFT);
        LayoutParams strip = new LayoutParams(0,dp(1),1);
        strip.setMargins(dp(12),0,dp(12),0);
        heading.addView(rule,strip);
        heading.addView(LauncherHud.text(a,"v"+BuildConfig.VERSION_NAME,tablet ? 16 : 13,HudTheme.ICE));
        heading.setPadding(dp(7),0,dp(10),0);

        LinearLayout graphics = line(rowHeight);
        a.tools.buttons(graphics);
        decorate(graphics,0);
        LinearLayout controls = line(rowHeight);
        a.button(controls,"操作设置",false,v -> a.controls());
        a.button(controls,"资金修改器",false,v -> a.tools.funds());
        decorate(controls,2);
        LinearLayout support = line(rowHeight);
        a.button(support,"图形与启动",false,v -> a.diagnostics());
        a.button(support,"更新与反馈",false,v -> a.updates.panel(""));
        decorate(support,4);
        LinearLayout data = line(rowHeight);
        a.updates.runtimeEntry(data,false);
        a.tools.locationButton(data,true);
        decorate(data,ReleaseFeed.enabled() ? 6 : 7);
        LinearLayout manual = line(rowHeight);
        a.button(manual,"操作指南",false,v -> ControlsHelp.show(a));
        decorate(manual,8);
    }

    private int dp(int n) { return LauncherHud.dp(a,n); }
    private LinearLayout panel() {
        LinearLayout panel = new LinearLayout(a);
        panel.setOrientation(VERTICAL);
        panel.setGravity(Gravity.CENTER);
        return panel;
    }
    private LinearLayout line(int height) {
        LinearLayout line = new LinearLayout(a);
        line.setGravity(Gravity.CENTER);
        menu.addView(line,MATCH_PARENT,height);
        return line;
    }
    private void decorate(LinearLayout line,int first) {
        for (int i=0;i<line.getChildCount();++i) {
            Button b = (Button)line.getChildAt(i);
            if (b.getText().length()<=6) b.setMaxLines(1);
            b.setAutoSizeTextTypeUniformWithConfiguration(10,tablet ? 20 : 16,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            b.getLayoutParams().height = rowHeight-dp(6);
            b.setCompoundDrawables(icon(first+i,HudTheme.ICE),null,null,null);
            b.setCompoundDrawablePadding(dp(4));
            b.setPadding(dp(14),dp(3),dp(16),dp(3));
        }
    }
    private Drawable icon(int kind,int color) {
        Drawable mark = new Symbol(kind,color);
        int side = dp(tablet ? 26 : 22);
        mark.setBounds(0,0,side,side);
        return mark;
    }

    private static final class Symbol extends Drawable {
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int kind;
        Symbol(int kind,int color) {
            this.kind = kind;
            ink.setColor(color);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeCap(Paint.Cap.ROUND);
            ink.setStrokeWidth(1.65f);
        }
        @Override public void draw(Canvas c) {
            c.save();
            c.translate(getBounds().left,getBounds().top);
            c.scale(getBounds().width()/24f,getBounds().height()/24f);
            switch (kind) {
                case 0:
                    c.drawRoundRect(2,4,22,17,2,2,ink);
                    c.drawLine(8,21,16,21,ink); c.drawLine(12,17,12,21,ink);
                    c.drawLine(6,13,6,11,ink); c.drawLine(10,13,10,8,ink); c.drawLine(14,13,14,10,ink);
                    break;
                case 1:
                    c.drawRoundRect(3,3,21,21,2,2,ink);
                    c.drawRect(7,3,16,9,ink); c.drawRect(7,14,17,21,ink); break;
                case 2:
                    c.drawRoundRect(1,6,23,19,5,5,ink);
                    c.drawLine(5,12,10,12,ink); c.drawLine(7.5f,9.5f,7.5f,14.5f,ink);
                    c.drawCircle(15,14,1,ink); c.drawCircle(19,10,1,ink); break;
                case 3:
                    c.drawCircle(12,12,9.5f,ink);
                    c.drawLine(8,8,12,12,ink); c.drawLine(16,8,12,12,ink);
                    c.drawLine(12,12,12,17,ink); c.drawLine(9,14,15,14,ink); break;
                case 4:
                    c.drawRect(5,5,19,19,ink); c.drawRect(9,9,15,15,ink);
                    for (int i=0;i<4;i++) {
                        c.drawLine(9,2,9,5,ink); c.drawLine(15,2,15,5,ink); c.rotate(90,12,12);
                    }
                    break;
                case 5:
                    for (int i=0;i<2;i++) {
                        c.drawArc(3,3,21,21,195,125,false,ink);
                        c.drawLine(19,6,19,2,ink); c.drawLine(19,6,15,6,ink); c.rotate(180,12,12);
                    }
                    break;
                case 6:
                    c.drawLine(12,3,12,15,ink); c.drawLine(7,10,12,15,ink); c.drawLine(17,10,12,15,ink);
                    c.drawLine(3,16,3,20,ink); c.drawLine(21,16,21,20,ink); c.drawLine(3,20,21,20,ink);
                    break;
                case 7:
                    c.drawRoundRect(2,7,22,20,2,2,ink);
                    c.drawLine(3,7,3,4,ink); c.drawLine(3,4,10,4,ink); c.drawLine(10,4,13,7,ink);
                    break;
                case 8:
                    c.drawRoundRect(2,4,12,19,2,2,ink); c.drawRoundRect(12,4,22,19,2,2,ink);
                    c.drawLine(5,9,9,9,ink); c.drawLine(15,9,19,9,ink); break;
                case 10:
                case 11:
                    c.drawRoundRect(3,3,21,21,2,2,ink);
                    if (kind==11) {
                        c.drawLine(7,12,11,16,ink); c.drawLine(11,16,17,8,ink);
                    }
                    break;
                case 9:
                    c.drawLine(7,4,19,12,ink); c.drawLine(7,20,19,12,ink); c.drawLine(7,4,7,20,ink);
                    break;
            }
            c.restore();
        }
        @Override public void setAlpha(int alpha) { ink.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { ink.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
