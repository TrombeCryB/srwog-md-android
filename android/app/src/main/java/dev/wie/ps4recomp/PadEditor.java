package dev.wie.ps4recomp;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;

import static dev.wie.ps4recomp.VirtualPad.*;

/** Work on a detached layout. Only Save publishes the new key geometry. */
final class PadEditor extends View {
    private static final String[] NAMES = {"方向键","左摇杆","右摇杆","△","○","×","□","L2","L1","R1","R2","OPTIONS"};
    private final VirtualPad pad = new VirtualPad();
    private final VirtualPadView.Painter painter;
    private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Dialog dialog;
    private final float density;
    private final TextView selector, size, visible;
    private int key=CIRCLE, pointer=-1;
    private float offsetX, offsetY;

    PadEditor(Activity a) {
        super(a);
        density = getResources().getDisplayMetrics().density;
        painter = new VirtualPadView.Painter(density);
        SharedPreferences prefs = a.getSharedPreferences("graphics_boot",0);
        pad.restore(prefs.getString("padLayout",""));
        dialog = new Dialog(a,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        FrameLayout root = new FrameLayout(a);
        root.setBackgroundColor(0xff091625);
        root.addView(this);
        LinearLayout top = bar(root, Gravity.TOP);
        selector = item(top,"",v -> {
            String[] choices=NAMES.clone();
            int selected=0;
            for (int i=0;i<choices.length;i++) {
                if (CONTROLS[i]==key) selected=i;
                if (!pad.visible(CONTROLS[i])) choices[i]+="  ·  已隐藏";
            }
            new AlertDialog.Builder(a).setTitle("选择按键").setSingleChoiceItems(choices,selected,
                (box,i)->{ key=CONTROLS[i]; refresh(); box.dismiss(); }).show();
        });
        item(top,"−",v->resize(-10));
        size=item(top,"",v->resize(100-Math.round(100*pad.scale(key))));
        item(top,"＋",v->resize(10));
        visible=item(top,"",v->{pad.hide(key,pad.visible(key));refresh();});
        LinearLayout bottom=bar(root,Gravity.BOTTOM);
        item(bottom,"取消",v->dialog.dismiss());
        item(bottom,"恢复默认",v->{pad.reset();refresh();});
        TextView save=item(bottom,"保存布局",v->{
            prefs.edit().putString("padLayout",pad.encode()).apply();
            dialog.dismiss();
        });
        save.setTextColor(0xff081624);
        save.setBackgroundColor(0xff81e4f4);
        outline.setColor(0xffffcc63);
        outline.setStyle(Paint.Style.STROKE);
        outline.setStrokeWidth(2*density);
        dialog.setContentView(root);
        dialog.getWindow().setLayout(-1,-1);
        dialog.getWindow().getDecorView().setSystemUiVisibility(
                SYSTEM_UI_FLAG_IMMERSIVE_STICKY | SYSTEM_UI_FLAG_FULLSCREEN | SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | SYSTEM_UI_FLAG_LAYOUT_STABLE);
        refresh();
    }
    void show(Runnable onClose) {
        dialog.setOnDismissListener(d->onClose.run());
        dialog.show();
        Toast.makeText(getContext(),"拖动按键调整位置，点左上角可选回隐藏的按键",Toast.LENGTH_SHORT).show();
    }
    private LinearLayout bar(FrameLayout root,int gravity) {
        LinearLayout bar=new LinearLayout(getContext());
        bar.setGravity(Gravity.CENTER);
        root.addView(bar,new FrameLayout.LayoutParams(-1,Math.round(50*density),gravity));
        return bar;
    }
    private TextView item(LinearLayout row,String text,OnClickListener listener) {
        TextView v=new TextView(getContext());
        v.setText(text);
        v.setGravity(Gravity.CENTER);
        v.setTextSize(15);
        v.setTextColor(Color.WHITE);
        v.setBackgroundColor(0xff1b354e);
        v.setOnClickListener(listener);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
        lp.setMargins(3,3,3,3);
        row.addView(v,lp);
        return v;
    }
    private void resize(int delta) {
        pad.size(key,(Math.round(pad.scale(key)*100)+delta)/100f);
        refresh();
    }
    private void refresh() {
        for (int i=0;i<CONTROLS.length;i++) if (key==CONTROLS[i]) selector.setText(NAMES[i]+" ▾");
        size.setText(Math.round(100*pad.scale(key))+"%");
        visible.setText(pad.visible(key)?"隐藏":"显示");
        invalidate();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        pad.layout(w,h,density);
    }
    @Override protected void onDraw(Canvas c) {
        painter.draw(c,pad,false,getWidth(),getHeight());
        if (pad.visible(key)) c.drawCircle(pad.x(key)*pad.unit,pad.y(key)*pad.unit,
                (key==PAD?83:key<0?68:key>=TRIANGLE?36:54)*pad.unit*pad.scale(key),outline);
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        int i=e.getActionIndex();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                int k=pad.hit(e.getX(),e.getY());
                if (k==0) return true;
                key=k;
                pointer=e.getPointerId(i);
                offsetX=pad.x(k)*pad.unit-e.getX();
                offsetY=pad.y(k)*pad.unit-e.getY();
                refresh();
                break;
            case MotionEvent.ACTION_MOVE:
                if (pointer<0) break;
                i=e.findPointerIndex(pointer);
                if (i>=0) {
                    pad.place(key,e.getX(i)+offsetX,e.getY(i)+offsetY);
                    invalidate();
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (e.getPointerId(i)==pointer) pointer=-1;
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: pointer=-1; break;
        }
        return true;
    }
}
