package dev.wie.ps4recomp;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.Random;

/** Shared launcher and field manual chrome. No SDL context or game files required. */
final class LauncherHud {
    private LauncherHud() {}

    static int dp(Context c, int n) {
        return Math.round(n*c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, String caption, int size, int color) {
        TextView t = new TextView(c);
        t.setText(caption);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(HudTheme.TYPEFACE);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(dp(c,2),0,dp(c,1),HudTheme.TEXT_SHADOW);
        return t;
    }

    static Button button(Context c, String label, boolean active, View.OnClickListener listener) {
        Button key = new Button(c);
        key.setText(label);
        key.setTextColor(active ? 0xffffe5ad : HudTheme.TEXT);
        key.setTypeface(HudTheme.TYPEFACE_BOLD);
        key.setAllCaps(false);
        key.setMaxLines(2);
        key.setAutoSizeTextTypeUniformWithConfiguration(10,16,1,TypedValue.COMPLEX_UNIT_SP);
        key.setShadowLayer(dp(c,2),0,dp(c,1),HudTheme.TEXT_SHADOW);
        key.setStateListAnimator(null);
        HudPlateDrawable plate = new HudPlateDrawable(dp(c,HudTheme.CHAMFER_DP)) {
            @Override public boolean isStateful() { return true; }
            @Override protected boolean onStateChange(int[] states) {
                boolean lit = false;
                for (int state : states)
                    if (state == android.R.attr.state_pressed || state == android.R.attr.state_focused)
                        lit = true;
                setPressed(lit);
                return true;
            }
        };
        tint(plate,active);
        key.setBackground(plate);
        key.setPadding(dp(c,10),dp(c,3),dp(c,12),dp(c,3));
        key.setOnClickListener(listener);
        return key;
    }

    static void tint(HudPlateDrawable plate,boolean active) {
        if (active) plate.setPalette(0xf44e4436,0xf3322c2c,0xef201e29,0xffeed19a,HudTheme.GOLD);
        else plate.setPalette(HudTheme.PLATE_TOP,HudTheme.PLATE_MID,HudTheme.PLATE_BOTTOM,
                HudTheme.BORDER,HudTheme.ICE);
    }

    static final class Sky extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path orbit = new Path();
        private final float[] stars = new float[520];
        private Shader field;
        @Override protected void onBoundsChange(Rect b) {
            if (b.isEmpty()) return;
            int w = b.width(), h = b.height();
            field = new RadialGradient(w*.28f,h*.3f,Math.max(w*.78f,h),
                    new int[]{0xff1a3864,0xff0c1d3b,0xff040a19},null,Shader.TileMode.CLAMP);
            Random rng = new Random(18);
            for (int i=0; i<stars.length; i+=2) {
                stars[i] = rng.nextFloat()*w;
                stars[i+1] = rng.nextFloat()*h;
            }
            orbit.reset();
            for (int i=0;i<3;i++) {
                orbit.moveTo(0,h*(.78f+i*.016f));
                orbit.quadTo(w*.42f,h*(.5f+i*.02f),w,h*(.07f+i*.025f));
            }
        }
        @Override public void draw(Canvas c) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            paint.setShader(field);
            c.drawRect(getBounds(),paint);
            paint.setShader(null);
            float unit = Math.max(1,getBounds().width()/1000f);
            paint.setStrokeWidth(unit);
            paint.setColor(0x89bcdfff);
            c.drawPoints(stars,paint);
            paint.setStrokeWidth(unit*1.7f);
            paint.setColor(0xbbe8f6ff);
            c.drawPoints(stars,0,76,paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(unit*.55f);
            paint.setColor(0x264ca8e8);
            c.drawPath(orbit,paint);
        }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    /** The dial is decorative. All interactive targets are accessible Android controls. */
    static final class Emblem extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RadialGradient halo = new RadialGradient(0,0,98,
                new int[]{0xff152e4f,0xff155490,0x411460b5,0x001460b5},
                new float[]{0,.65f,.82f,1},Shader.TileMode.CLAMP);
        private final RadialGradient moon = new RadialGradient(7,11,84,
                new int[]{0xff04081a,0xff0a1430,0xff113562,0xff5eafe1,0xffedffff},
                new float[]{0,.7f,.89f,.965f,1},Shader.TileMode.CLAMP);
        private final LinearGradient metal = new LinearGradient(0,-24,0,22,
                new int[]{0xffffffff,0xffeef7ff,0xff96bddc,0xfff2fcff},
                new float[]{0,.53f,.56f,1},Shader.TileMode.CLAMP);

        Emblem(Context c) {
            super(c);
            setContentDescription("超级机器人大战 OG 月之民");
        }
        @Override protected void onDraw(Canvas c) {
            float scale = Math.min(getWidth()/238f,getHeight()/202f);
            c.translate(getWidth()*.5f,getHeight()*.5f);
            c.scale(scale,scale);
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.WHITE);
            p.setShader(halo);
            c.drawCircle(0,0,98,p);
            p.setShader(moon);
            c.drawCircle(0,0,71,p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(.6f);
            p.setColor(0x99639dc9);
            c.drawCircle(0,0,76,p);
            c.drawCircle(0,0,93,p);
            for (int i=0;i<120;i++) {
                boolean major = i%5==0;
                p.setColor(major ? HudTheme.ICE : 0x9176b3dd);
                p.setStrokeWidth(major ? 1.25f : .65f);
                c.drawLine(0,-89,0,major ? -81 : -86,p);
                c.rotate(3);
            }
            p.setStrokeWidth(2);
            p.setColor(0xff92dbff);
            c.drawArc(-94,-94,94,94,200,48,false,p);
            c.drawArc(-94,-94,94,94,20,48,false,p);
            p.setColor(HudTheme.GOLD);
            c.drawArc(-94,-94,94,94,288,11,false,p);
            c.drawArc(-94,-94,94,94,108,11,false,p);
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(HudTheme.TYPEFACE_BOLD);
            p.setShadowLayer(3,0,1,HudTheme.TEXT_SHADOW);
            p.setTextSize(12);
            p.setColor(0xffcde8ff);
            c.drawText("超级机器人大战 OG",0,-31,p);
            p.setTextSize(46);
            p.setTextSkewX(-.13f);
            p.setShader(metal);
            c.drawText("月之民",-2,17,p);
            p.setShader(null);
            p.setTextSkewX(0);
            p.setTextSize(9);
            p.setLetterSpacing(.12f);
            p.setColor(0xffffdfa2);
            c.drawText("THE MOON DWELLERS",0,39,p);
            p.setLetterSpacing(0);
            p.clearShadowLayer();
        }
    }
}
