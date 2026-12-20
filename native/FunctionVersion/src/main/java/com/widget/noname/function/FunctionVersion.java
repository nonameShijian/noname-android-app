package com.widget.noname.function;

import static com.kongzue.dialogx.dialogs.PopTip.tip;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewpager2.widget.ViewPager2;

import com.alibaba.fastjson.JSON;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.tencent.mmkv.MMKV;
import com.widget.noname.function.FunctionKey;
import com.widget.noname.Settings;
import com.widget.noname.function.functionlibrary.bridge.BridgeHelper;
import com.widget.noname.function.functionlibrary.bridge.OnJsBridgeCallback;
import com.widget.noname.common.function.BaseFunction;
import com.widget.noname.common.manager.WebViewManager;
import com.widget.noname.common.util.FileConstant;
import com.widget.noname.function.functionlibrary.data.ExtensionInfo;
import com.widget.noname.function.functionlibrary.data.ImportEventViewModel;
import com.widget.noname.eventbus.GameExitEvent;
import com.widget.noname.eventbus.ServerIpSetEvent;
import com.widget.noname.eventbus.EnableImportedExtensionEvent;
import com.widget.noname.eventbus.GameStartEvent;
import com.widget.noname.eventbus.SettingsChangeEvent;
import com.widget.noname.eventbus.UpdateExtListEvent;
import com.widget.noname.function.functionversion.R;
import com.widget.noname.function.functionversion.subfragment.ExtManageFragment;
import com.widget.noname.common.util.PagerHelper;
import com.widget.noname.util.TabHelper;
import com.widget.noname.function.functionversion.adapter.VersionControlViewPagerAdapter;
import com.widget.noname.function.functionversion.subfragment.VersionControlFragment;
import com.widget.noname.theme.ThemedStyler;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.HashMap;
import java.util.List;

public class FunctionVersion extends BaseFunction implements OnJsBridgeCallback {
    private static final String TAG = "FunctionVersion";

    private ImportEventViewModel viewModel;

    private ExtManageFragment extManageFragment;

    private VersionControlFragment versionControlFragment;

    public FunctionVersion(@NonNull Context context) {
        super(context);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (!EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().register(this);
        }
        // 把旧版本固定在桌面、仍指向 SplashScreenActivity 的快捷方式升级为直接进入游戏
        com.widget.noname.function.functionversion.util.VersionShortcut
                .upgradePinnedShortcuts(getContext());
    }

    @Override
    public View onCreateView(Context context, @Nullable ViewGroup container) {
        return LayoutInflater.from(context).inflate(R.layout.function_version, container, false);
    }

    @Override
    protected void onViewCreated(View view) {
        super.onViewCreated(view);

        viewPager2 = view.findViewById(R.id.view_pager2);
        viewPager2.setOrientation(ViewPager2.ORIENTATION_HORIZONTAL);
        adapter = new VersionControlViewPagerAdapter((FragmentActivity) getContext());
        adapter.addFragment(PagerHelper.SUB_FRAGMENT_UPDATE_SOURCE);
        adapter.addFragment(PagerHelper.SUB_FRAGMENT_VERSION);
        adapter.addFragment(PagerHelper.SUB_FRAGMENT_EXT_MANAGE);
        viewPager2.setAdapter(adapter);

        TabLayout tabLayout = view.findViewById(R.id.tab_layout);
        // Tab 文字与指示器颜色跟随主题
        ThemedStyler.tabs(tabLayout, getContext());
        new TabLayoutMediator(tabLayout, viewPager2, (tab, position) -> {
            tab.setText(getContext().getString(TAB_TITLES[position]));
            // Material 的 Tab 默认 textAllCaps=true，英文会被强制显示为大写
            TabHelper.disableAllCaps(tab);
        }).attach();
        // 首次回调时第一个 tab 的文字控件可能尚未就绪，attach 后整体再处理一次
        TabHelper.disableAllCaps(tabLayout);

        TextView textView = view.findViewById(R.id.text_import_file);
        textView.setVisibility(View.GONE);

        // 延迟到 ViewPager 滑动到对应页面时再设置回调
        viewPager2.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                update(position);
                // 切换页面后 TabLayout 会重新布局 tab 文字控件，
                // 之前设置的 allCaps=false 会丢失，这里重新关闭一次。
                TabHelper.disableAllCaps(tabLayout);
            }
        });

        // 将 context 强转为 FragmentActivity
        if (!(getContext() instanceof FragmentActivity activity)) {
            throw new IllegalStateException("Context must be an instance of FragmentActivity");
        }

        viewModel = new ViewModelProvider(activity).get(ImportEventViewModel.class);
        viewModel.getNavigationEvent().observe(activity, event -> {
            if (event == null || !event.isFor(FunctionKey.VERSION)) return;

            String tabName = event.getTabName();
            // 按稳定 key 查找目标页位置（与显示语言无关）
            int targetPosition = -1;
            for (int i = 0; i < TAB_KEYS.length; i++) {
                if (TAB_KEYS[i].equals(tabName)) {
                    targetPosition = i;
                    break;
                }
            }
            if (targetPosition != -1) {
                int finalTargetPosition = targetPosition;
                // 延迟 100ms 执行
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    viewPager2.setCurrentItem(finalTargetPosition, true); // true 表示启用滑动动画
                    update(finalTargetPosition);
                }, 100);
            }
        });
    }

    /** tab 的稳定 key，与 PagerHelper 及 adapter 的添加顺序一一对应 */
    private static final String[] TAB_KEYS = new String[]{
            PagerHelper.SUB_FRAGMENT_ASSET,
            PagerHelper.SUB_FRAGMENT_VERSION,
            PagerHelper.SUB_FRAGMENT_EXT_MANAGE,
    };

    /** tab 的显示标题，使用字符串资源以跟随系统语言 */
    private static final int[] TAB_TITLES = new int[]{
            com.widget.noname.function.functionlibrary.R.string.tab_update_source,
            com.widget.noname.function.functionlibrary.R.string.tab_version,
            com.widget.noname.function.functionlibrary.R.string.tab_ext_manage,
    };

    private ViewPager2 viewPager2 = null;
    private VersionControlViewPagerAdapter adapter = null;

    private BridgeHelper bridgeHelper = null;
    private WebView webView = null;

    private boolean startGameWhenSetIp = false;

    /**
     * 扩展开关状态缓存。
     *
     * <p>状态是异步从 WebView 的 IndexedDB 查回来的，而回调到达时
     * {@link #extManageFragment} 可能还没就绪（页面刚创建、Fragment 尚未取到），
     * 那样查到的结果就丢了 —— 界面上开关会一直停在「关闭」。
     *
     * <p>所以这里把每次查到的状态都记下来，等界面可用时再回填。
     */
    private final Map<String, Boolean> extStateCache = new HashMap<>();

    /**
     * 把缓存里的扩展开关状态回填到当前界面。
     *
     * <p>状态查询是异步的，回调可能在 {@code extManageFragment} 就绪之前到达。
     * 那些状态先存进 {@link #extStateCache}，这里在界面可用时统一补上，
     * 避免开关一直显示成「关闭」。
     */
    private void applyCachedExtensionStates() {
        if (extManageFragment == null || extStateCache.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Boolean> e : extStateCache.entrySet()) {
            extManageFragment.updateExtensionState(e.getKey(), e.getValue());
        }
    }

    /**
     * 等 ViewPager2 把扩展管理页创建出来后，再绑定回调并回填状态。
     *
     * <p>{@code onPageSelected} 触发时目标 Fragment 可能还没建好
     * （{@code adapter.getFragment()} 返回 null）。这里短间隔重试几次，
     * 拿到 Fragment 后立刻补贴回调、刷新列表、回填已查到的开关状态。
     *
     * @param attempt 已重试次数
     */
    private void retryBindExtFragment(int attempt) {
        final int MAX_ATTEMPT = 20;
        final long DELAY_MS = 100L;
        if (attempt >= MAX_ATTEMPT) {
            Log.w(TAG, "扩展页 Fragment 始终未创建，放弃绑定");
            return;
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (adapter == null) {
                return;
            }
            Fragment fragment = adapter.getFragment(PagerHelper.SUB_FRAGMENT_EXT_MANAGE);
            if (fragment instanceof ExtManageFragment) {
                extManageFragment = (ExtManageFragment) fragment;
                extManageFragment.setBridgeCallback(FunctionVersion.this);
                extManageFragment.updateExtensionList();
                applyCachedExtensionStates();
            } else {
                retryBindExtFragment(attempt + 1);
            }
        }, DELAY_MS);
    }

    private void update(int position) {
        // 当切换到扩展管理页面时，获取并设置回调
        if (position == adapter.getItemPosition(PagerHelper.SUB_FRAGMENT_EXT_MANAGE)) {
            // 进入扩展管理页时必须先保证桥接 WebView 可用：
            // 扩展开关状态存在游戏页面的 IndexedDB 里，只能通过 jsBridge 查询。
            // 原来只在 onResume() 里初始化，而进这个页面的路径不一定触发它，
            // 结果 bridgeHelper 为 null，所有状态查询被跳过，
            // 界面上原本开着的扩展就一律显示成关闭。
            initWebView();

            Fragment fragment = adapter.getFragment(PagerHelper.SUB_FRAGMENT_EXT_MANAGE);
            // ViewPager2 是异步创建 Fragment 的：onPageSelected 时目标页可能还没建好，
            // getFragment() 会返回 null。这时如果直接放弃，extManageFragment 就一直是空，
            // 从 WebView 查回来的开关状态没有地方可写，界面会永远停在「关闭」。
            if (fragment == null) {
                retryBindExtFragment(0);
                return;
            }
            if (fragment instanceof ExtManageFragment) {
                extManageFragment = (ExtManageFragment) fragment;
                extManageFragment.setBridgeCallback(FunctionVersion.this);
                extManageFragment.updateExtensionList();

                // 把之前查到、但当时界面还没就绪的状态补上。
                // 否则开关会一直显示成关闭，直到下一次有人重新查询。
                applyCachedExtensionStates();

                if (null != bridgeHelper) {
                    if (!bridgeHelper.getExtensions()) {
                        Log.w(TAG, "WebView JS 尚未就绪，扩展状态将在页面加载完成后自动同步");
                    }
                } else {
                    Log.w(TAG, "bridgeHelper 仍为 null，扩展开关状态无法同步");
                }
            }
        }
        // 当切换到版本管理页面时，刷新列表
        else if (position == adapter.getItemPosition(PagerHelper.SUB_FRAGMENT_VERSION)) {
            // 延迟 100ms 执行
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                Fragment fragment = adapter.getFragment(PagerHelper.SUB_FRAGMENT_VERSION);
                if (fragment instanceof VersionControlFragment) {
                    Log.e(TAG, "VersionControlFragment updateVersionList");
                    versionControlFragment = (VersionControlFragment) fragment;
                    versionControlFragment.updateVersionList();
                }
                else Log.e(TAG, "VersionControlFragment not");
            }, 100);
        }
    }

    // 判断游戏目录
    private boolean checkGamePath(boolean showToast) {
        String path = MMKV.defaultMMKV().getString(FileConstant.GAME_PATH_KEY, null);

        if (path == null) {
            if (showToast) tip(com.widget.noname.function.functionlibrary.R.string.gamemain_error_not_set).iconError().show();
            return false;
        }

        File file = new File(path);

        if (!file.exists() || !file.isDirectory()) {
            if (showToast) tip(com.widget.noname.function.functionlibrary.R.string.gamemain_error_not_set_or_invalid).iconError().show();
            return false;
        }
        return true;
    }

    private void initWebView() {
        if (!checkGamePath(false)) {
            return;
        }
        if (webView != null) return;
        if (bridgeHelper != null) return;
        webView = new WebView(getContext());
        webView.setVisibility(View.INVISIBLE);

        ViewGroup root = ((Activity) getContext()).findViewById(com.widget.noname.function.functionlibrary.R.id.root_view);
        if (root != null) {
            root.addView(webView);
            bridgeHelper = new BridgeHelper(webView, this);
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onServerIpSetEvent(ServerIpSetEvent event) {
        if (!checkGamePath(true)) return;

        startGameWhenSetIp = event.isStartGameAfterwards();
        bridgeHelper.setServerIp(event.getIp(), event.isStartGameAfterwards());
    }

    public void startGame() {
        if (!checkGamePath(true)) return;
        if (viewModel != null) {
            viewModel.navigateTo(FunctionKey.GAME_SHELL, "emptyTabName");
        } else {
            tip(com.widget.noname.function.functionlibrary.R.string.common_error_launch_game_failed).iconError().show();
        }
    }

    @Override
    public void onExtensionGet(String[] extensions) {
        if (null != extensions) {
            if (null != bridgeHelper) {
                // 获取所有已安装扩展的状态
                for (String ext : extensions) {
                    if (null != ext && !ext.isEmpty()) {
                        bridgeHelper.getExtensionState(ext);
                    }
                }
                // 获取所有未安装扩展的状态
                if (extManageFragment != null) {
                    List<String> extList = Arrays.asList(extensions);
                    for (ExtensionInfo extensionInfo : extManageFragment.extensionList) {
                        if (!extList.contains(extensionInfo.getName())){
                            bridgeHelper.getExtensionState(extensionInfo.getName());
                        }
                    }
                }
            }
        }
    }

    @Override
    public void onExtensionStateGet(String ext, boolean state) {
        if (ext == null || ext.isEmpty()) {
            return;
        }
        // 先记下来：回调可能比界面就绪更早到
        extStateCache.put(ext, state);
        if (extManageFragment != null) {
            extManageFragment.updateExtensionState(ext, state);
        }
    }

    /**
     * 扩展列表重建后，对状态未知的项补一次查询。
     *
     * <p>状态存在游戏页面的 IndexedDB 里（键 {@code extension_<名字>_enable}），
     * 由 {@code assets/html/start.js} 的 {@code getExtensionState} 读出来再回调原生层。
     * 页面就绪时（{@code onJsReady}）原生层会统一拉一次，
     * 但导入扩展回到扩展页时列表会重建，那一次同步的结果就被丢掉了 ——
     * 于是原本开着的扩展显示成关闭。这里把未知项逐个补查回来。
     */
    @Override
    public void onExtensionStateQuery(String ext) {
        if (bridgeHelper != null && ext != null && !ext.isEmpty()) {
            bridgeHelper.getExtensionState(ext);
        }
    }

    @Override
    public void onExtensionEnable(String ext) {
        if (bridgeHelper != null) {
            bridgeHelper.enableExtension(ext,  true);
        }
    }

    @Override
    public void onExtensionDisable(String ext) {
        if (bridgeHelper != null) {
            bridgeHelper.enableExtension(ext, false);
        }
    }

    @Override
    public void onExtensionRemove(String ext) {
        if (bridgeHelper != null) {
            bridgeHelper.removeExtension(ext);
        }
        // 扩展文件已经删掉了，但界面上那一项还留在列表里 ——
        // 详情弹窗（ExtensionDetailDialog）删除时只回调到这里，
        // 自己不做任何列表刷新，所以必须在这补一次。
        // updateExtensionList() 会重新扫描磁盘，目录已不在，该项自然消失。
        if (extManageFragment != null) {
            extManageFragment.updateExtensionList();
        }
    }

    @Override
    public void onServeIpSet() {
        if (startGameWhenSetIp) {
            startGame();
        }
    }

    @Override
    public void onPageStarted() {
        if (bridgeHelper != null) {
            bridgeHelper.getExtensions();
        }
    }

    @Override
    public void onRecentIpUpdate(String ips) {
        if (null != ips) {
            String[] split = ips.split(",");

            List<String> ipList = new ArrayList<>();

            for (String ip : split) {
                int index = ip.lastIndexOf(":8080");
                if (index > 0) {
                    ip = ip.substring(0, index);
                }

                ipList.add(ip);
            }

            String json = JSON.toJSONString(ipList);
            MMKV.defaultMMKV().encode(FileConstant.IP_LIST_KEY, json);
        }
    }

    @Override
    public void onCloseDB() {

    }

    @Override
    public void onResume() {
        super.onResume();
//        if (!Settings.getDisableLoadAssets()) {
//            initWebView();
//        }
        initWebView();
    }

    @Override
    public void onPause() {
        super.onPause();
        destroyWebView();
    }

    @Override
    public void onDestroy() {
        destroyWebView();
        if (EventBus.getDefault().isRegistered(this)) {
            EventBus.getDefault().unregister(this);
        }
    }

    public void destroyWebView() {
        if (webView != null) {
            WebViewManager.destroy(webView);
            webView = null;
        }
        bridgeHelper = null;
    }

    // 处理游戏开始事件
    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onGameStartEvent(GameStartEvent event) {
        // 处理游戏开始逻辑
        destroyWebView();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onGameExitEvent(GameExitEvent event) {
//        if (!Settings.getDisableLoadAssets()) {
//            initWebView();
//        }
        destroyWebView();
        initWebView();
        // 自动刷新
        if (viewPager2 != null) update(viewPager2.getCurrentItem());
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onSettingsChangeEvent(SettingsChangeEvent event) {
        switch (event.getKey()) {
            case Settings.KEY_PROTOCOL: {
                destroyWebView();
                if (!Settings.getDisableLoadAssets()) {
                    initWebView();
                }
                break;
            }
            case Settings.KEY_HOSTNAME: {
                // http/s下切换域名才有效
                Log.e(TAG, "Settings.KEY_HOSTNAME");
                if (Settings.getProtocol().startsWith("http")) {
                    destroyWebView();
                    if (!Settings.getDisableLoadAssets()) {
                        initWebView();
                    }
                }
                break;
            }
            case Settings.KEY_DISABLE_LOAD_ASSETS: {
                if (Settings.getDisableLoadAssets()) {
                    destroyWebView();
                }
                break;
            }
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onUpdateExtListEvent(UpdateExtListEvent event) {
        if (bridgeHelper != null) {
            bridgeHelper.getExtensions();
        }
        else {
            Log.e(TAG, "getExtensions: bridgeHelper is null");
        }
    }

    /**
     * 扩展刚导入到当前本体，立刻让游戏把它设为启用。
     *
     * <p>调用 {@code bridgeHelper.enableExtension(name, true)}，它在 JS 侧会
     * 把名字加进 {@code lib.config.extensions} 并写
     * {@code extension_<名字>_enable = true}，效果等同于用户在扩展页手动打开。
     * 这样导入完不用再跑去扩展页点一次。
     *
     * <p>桥接 WebView 可能还没建好或 JS 还没就绪（导入时用户可能在版本页、
     * 导入页），所以要等就绪再执行，见 {@link #enableExtensionWhenReady}。
     */
    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEnableImportedExtensionEvent(EnableImportedExtensionEvent event) {
        String extName = event == null ? null : event.getExtensionName();
        if (extName == null || extName.isEmpty()) {
            return;
        }
        Log.i(TAG, "收到启用扩展请求: " + extName);
        enableExtensionWhenReady(extName, 0);
    }

    /**
     * 等桥接就绪后把扩展设为启用。
     *
     * @param extName 扩展名
     * @param attempt 已重试次数
     */
    private void enableExtensionWhenReady(String extName, int attempt) {
        final int MAX_ATTEMPT = 50;   // × 100ms ≈ 5 秒
        final long DELAY_MS = 100L;
        if (attempt >= MAX_ATTEMPT) {
            Log.w(TAG, "桥接始终未就绪，放弃自动启用扩展: " + extName
                    + "（下次启动会通过 importExtensionName 兜底）");
            return;
        }

        // 保证桥接 WebView 已创建
        initWebView();

        if (bridgeHelper != null && bridgeHelper.isJsReady()) {
            Log.i(TAG, "桥接就绪，启用扩展: " + extName);
            bridgeHelper.enableExtension(extName, true);
            // 启完刷新一次状态，让扩展页（如果开着）同步显示
            bridgeHelper.getExtensions();
            return;
        }

        new Handler(Looper.getMainLooper()).postDelayed(
                () -> enableExtensionWhenReady(extName, attempt + 1), DELAY_MS);
    }
}
