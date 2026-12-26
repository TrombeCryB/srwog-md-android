package dev.wie.ps4recomp;

import android.app.Activity;
import android.app.AlertDialog;

final class ControlsHelp {
    static void show(Activity a) {
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("操作指南")
            .setMessage("确认与返回\n同一位置快速双击相当于按 ○。双指轻点或点屏幕上的 × 返回。\n\n"
                +"地图与菜单\n轻点机体或空地打开指令。按住拖动控制摇杆，双指张开或捏合缩放，双指横滑切换目标。菜单先点选一行，再点高亮行确认。\n\n"
                +"演出与剧情\n单指按住半秒快进，松手恢复。右侧向内滑打开轮盘，上下滑动查看更多指令。\n\n"
                +"存档与读档\n地图空地 → 中途保存，标题页选 CONTINUE 继续。轮盘快捷读档会发送 L1＋R1＋OPTIONS 并短暂保持 OPTIONS，未保存进度会丢失。\n\n"
                +"虚拟按键\n轮盘开启后暂停原生手势。轮盘可调透明度和布局，关闭按键恢复手势。长按桌面图标可重新进入设置。")
            .setPositiveButton("知道了",null).show();
    }
}
