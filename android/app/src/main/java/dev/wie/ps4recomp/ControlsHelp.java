package dev.wie.ps4recomp;

import android.app.Activity;
import android.app.Dialog;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;

/** One offline field manual shared by the launcher, pause menu and in-game wheel. */
final class ControlsHelp {
    private static final String[][] CHAPTERS = {
        {"触摸操作",
            "地图移动与确认", "点机体或空地，光标移到目标后确认。按住任意位置再拖动，手指落点就是摇杆中心。回到中心或抬手停止，拖动结束不会自动确认。",
            "菜单与武器", "点一行移到该行，再点高亮行确认。想直接按 ○，在同一位置快速双击。双指轻点或点屏幕上的 × 返回。",
            "缩放与切换", "双指张开放大地图，捏合缩小。双指向左或向右平移可切换目标。",
            "剧情与战斗", "单指按住约半秒发送 R1＋○ 快进，松手恢复。若触摸无反应，先检查轮盘是否开启了虚拟按键。"},
        {"指令轮盘",
            "从屏幕右侧向内滑", "上下滑动轮盘查看更多。点中央收起。切换速度可选常速、智能变速或 2×。智能模式在识别到战斗时切到 2×。",
            "跳过与自动跳过", "「跳過演出」发送 R1＋OPTIONS，仅可跳过的剧情或演出会响应。「自動跳過」会在战斗演出时反复发送 ×。",
            "指令与整备", "全局指令对应 □，机体详情对应 △。切换机体的左右半边分别是 L1、R1。整备操作栏可换机、加减、返回和确认。",
            "显示与工具", "画面比例可选原生 16:9、智能或全屏。其余入口包括虚拟按键、快捷读档、按键布局、操作指南和返回启动器。返回启动器不会自动保存。"},
        {"按键与手柄",
            "切换输入方式", "轮盘开启虚拟按键后，可拖动下方滑条调透明度。此时普通触摸手势暂停，仍可打开轮盘。关闭虚拟按键后恢复手势。",
            "调整布局", "在轮盘选「按鍵佈局」，或在启动器打开「操作设置」。拖动按键移动，用 − / ＋ 调整大小，点百分比恢复 100%。点左上角列表找回隐藏的键，再点「显示」。最后点「保存布局」。",
            "标准安卓手柄", "使用原生手柄模式。下方 A＝×，右侧 B＝○，左侧 X＝□，上方 Y＝△。Start 对应 OPTIONS，Select 对应触摸板按下。支持方向键、双摇杆、肩键与扳机。"},
        {"存档与读档",
            "地图中途保存", "点空地打开指令，选中途保存。若确认覆盖，旧中途进度会被替换。出现写入提示后，下一次从标题画面选 CONTINUE。",
            "过关与整备", "在 SAVE 列表选新建或已有记录。点高亮行确认，覆盖前核对时间和关卡。读取关卡存档请选 LOAD。",
            "快捷读档会放弃未保存进度", "轮盘确认后会短按 L1＋R1＋OPTIONS，再保持 OPTIONS 数秒。它模拟手柄操作，能否读入取决于游戏所处的画面。",
            "切到后台", "按 Home 或从轮盘返回启动器可暂离。系统可能回收后台进程，离开前请手动存档。"},
        {"备份与资金",
            "先备份，再修改", "保存并退出游戏。在启动器打开「存档管理」，选择导出全部或单个存档。把 ZIP 保存在应用目录以外，卸载前尤其要检查备份。",
            "导入存档 ZIP", "选择本应用导出的 ZIP 或含完整同版本 SAVEDATA-OMI 目录的存档包。预览冲突后再确认。不要选 GameData.zip 或单个 .SAV，暂不转换 PS3 存档。",
            "调整关卡资金", "打开「资金修改器」，选择支持的关卡存档，输入 0 至 99,999,999，核对后确认。修改后从 LOAD 读取。中途档和系统档不参与修改。",
            "恢复上次备份", "导入和资金修改共用一份本机备份。想撤销时，在下一次操作前到「存档管理」恢复。"},
        {"画质与帧率",
            "选择画质", "性能为 720p，均衡为 900p，高清为 1080p。点「画质细项」单独调整分辨率、过滤、锐化、预热和异步呈现。保存后下次启动生效。",
            "地图慢或头像花屏", "大地图或整备掉帧可试「地图流畅」。头像或机体花屏可试「纹理保守」。两者均保留分辨率。建议从同一存档对比，不适合时选「默认」。",
            "送显上限", "可选原帧率、30、45、60 FPS。限帧控制画面输出，不负责加速。额外合成可能增加负担。卡顿时先试原帧率。兼容模式暂停限帧和调优。",
            "帧率显示", "渲染指运行库提交画面的速率，送显指显示层输出速率。打开帧率显示后，最近一次渲染采样也会写入诊断报告。"},
        {"安装与排错",
            "安装与更新", "同签名 APK 可直接覆盖。首次导入先解压外层包，预留 8 GB，选择未解压的 GameData.zip。切换数据位置不会搬运资源，两处共用存档。",
            "启动闪退", "先试「下载运行环境」检查匹配版本，再到「图形与启动」尝试兼容模式。Turnip 仅适用于兼容的 Adreno。若系统缺少 BCn 且没有可用驱动，降低分辨率无法解决。",
            "找回启动页", "开启直进游戏后，可在轮盘返回启动器取消勾选。支持桌面快捷方式时，也可长按应用图标选「画质与存档」，再返回启动页。",
            "反馈问题", "通过「更新与反馈」描述机型、关卡与复现步骤。发送前检查报告并删除隐私信息，也可复制或分享。"}
    };

    static void show(Activity activity) {
        new ControlsHelp(activity).open();
    }

    private final Activity a;
    private final Dialog dialog;
    private final LinearLayout page;
    private final ScrollView reader;
    private final Button[] tabs = new Button[CHAPTERS.length];
    private final TextView title;

    private ControlsHelp(Activity activity) {
        a = activity;
        dialog = new Dialog(a,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        reader = new ScrollView(a);
        page = new LinearLayout(a);
        title = LauncherHud.text(a,"",19,HudTheme.TEXT);
    }

    private int dp(int n) { return LauncherHud.dp(a,n); }

    private void open() {
        LinearLayout base = new LinearLayout(a);
        base.setOrientation(LinearLayout.VERTICAL);
        base.setPadding(dp(14),dp(5),dp(14),dp(8));
        base.setBackground(new LauncherHud.Sky());
        LinearLayout header = new LinearLayout(a);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8),0,0,0);
        TextView label = LauncherHud.text(a,"操作指南",20,HudTheme.TEXT);
        label.setTypeface(HudTheme.TYPEFACE_BOLD);
        header.addView(label);
        header.addView(title,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        header.addView(LauncherHud.button(a,"关闭",false,v -> dialog.dismiss()),dp(94),dp(44));
        base.addView(header,MATCH_PARENT,dp(48));
        LinearLayout main = new LinearLayout(a);
        base.addView(main,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        LinearLayout chapters = new LinearLayout(a);
        chapters.setOrientation(LinearLayout.VERTICAL);
        chapters.setGravity(Gravity.CENTER);
        ScrollView index = new ScrollView(a);
        index.setFillViewport(true);
        index.addView(chapters);
        main.addView(index,dp(Math.min(180,Math.max(110,a.getResources().getConfiguration().screenWidthDp/4))),MATCH_PARENT);
        int height = Math.min(64,Math.max(41,(a.getResources().getConfiguration().screenHeightDp-62)/tabs.length));
        for (int i=0;i<tabs.length;i++) {
            final int which = i;
            tabs[i] = LauncherHud.button(a,CHAPTERS[i][0],false,v -> select(which));
            chapters.addView(tabs[i],MATCH_PARENT,dp(height));
        }
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16),0,dp(10),dp(8));
        reader.setScrollbarFadingEnabled(false);
        reader.addView(page);
        main.addView(reader,new LinearLayout.LayoutParams(0,MATCH_PARENT,1));
        title.setGravity(Gravity.CENTER);
        title.setTypeface(HudTheme.TYPEFACE_BOLD);
        title.setMaxLines(1);
        title.setAutoSizeTextTypeUniformWithConfiguration(11,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        select(0);
        dialog.setContentView(base);
        dialog.show();
        dialog.getWindow().setLayout(MATCH_PARENT,MATCH_PARENT);
    }

    private void select(int chapter) {
        for (int i=0;i<tabs.length;i++) {
            boolean active = i==chapter;
            tabs[i].setSelected(active);
            tabs[i].setTextColor(active ? 0xffffe5ad : HudTheme.TEXT);
            LauncherHud.tint((HudPlateDrawable)tabs[i].getBackground(),active);
        }
        String[] content = CHAPTERS[chapter];
        page.removeAllViews();
        title.setText("0"+(chapter+1)+"   /   "+content[0]);

        for (int i=1;i<content.length;i++) {
            boolean heading = (i%2)==1;
            TextView t = LauncherHud.text(a,content[i],heading?15:14,heading?0xfff4cf91:HudTheme.TEXT);
            t.setGravity(Gravity.START);
            t.setLineSpacing(dp(1),1);
            t.setPadding(0,dp(heading?10:2),0,0);
            page.addView(t);
        }
        reader.scrollTo(0,0);
    }
}
