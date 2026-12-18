package com.diamon.mini;

import android.graphics.Typeface;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import com.google.android.gms.ads.AdListener;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.AdLoader;
import com.google.android.gms.ads.nativead.NativeAd;
import com.google.android.gms.ads.nativead.NativeAdOptions;
import com.google.android.gms.ads.nativead.NativeAdView;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Html;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.diamon.mini.ads.InterstitialAdManager;
import com.diamon.mini.core.ChipEmulation;
import com.diamon.mini.core.MiniproExecutor;
import com.diamon.mini.core.MiniproOperationService;
import com.diamon.mini.core.ProgrammerModel;
import com.diamon.mini.core.UsbController;
import com.diamon.mini.billing.BillingManager;
import com.diamon.mini.pro.ProAccessDialog;
import com.diamon.mini.pro.ProPassManager;
import com.diamon.mini.pro.ProToolsDialog;
import com.diamon.mini.report.TechnicalReport;
import com.diamon.mini.terminal.TerminalExecutor;
import com.diamon.mini.ui.IntegrityDialog;
import com.diamon.mini.ui.ReportDialog;
import com.diamon.mini.ui.views.LogScrollView;
import com.diamon.mini.ui.views.PinoutView;
import com.diamon.mini.utils.AssetHelper;
import com.diamon.mini.utils.ChipDatabase;
import com.diamon.mini.vault.SafetyVaultManager;
import com.diamon.mini.vault.VaultDialog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MiniproApp";
    private static final String PREFS = "minipro_prefs";
    private static final String KEY_EXPORT_URI = "export_uri";
    private static final String KEY_WORKING_DIR = "working_dir";
    private static final String KEY_LAST_READ_FILE = "last_read_file";
    private static final String KEY_LAST_VERSION = "last_version_code";
    private static final String KEY_SELECTED_CHIP = "selected_chip_model";
    private static final String KEY_SELECTED_DEVICE = "selected_device_model";

    // Used to load the 'mini' native library on application startup.
    static {
        System.loadLibrary("mini");
    }

    private UsbController usbController;
    private MiniproExecutor miniproExecutor;
    private MiniproExecutor.Callback miniproCallback;
    private TerminalExecutor terminalExecutor;
    private volatile boolean programmerInBootloader = false;

    // UI
    private LinearLayout layoutLoading, layoutMainUI;
    private LogScrollView scrollLog;
    private TextView tvStatus, tvLog, tvLoadingText, tvOperationStatus;
    private Spinner spinnerDevices;
    private Button btnConnect, btnRead, btnWrite, btnImport, btnExport;
    private Button btnQuickClear, btnEraseChip, btnVerify;
    private Button btnSearchChip, btnAutodetectChip;
    private FrameLayout bannerContainer;
    private AdView adViewBanner;
    private View nativeAdCard;
    private NativeAdView nativeAdView;
    private NativeAd currentNativeAd;
    private EditText etChipModel;

    // Terminal interactiva
    private ImageButton btnAbort, btnSend, btnHistoryPrev, btnHistoryNext;
    private ImageButton btnArrowLeft, btnArrowRight, btnTab, btnDelete;
    private ImageButton btnPaste, btnCopyLog, btnTerminalClear, btnToggleControls;
    private EditText etCommand;
    private TextView tvPrompt;
    private LinearLayout layoutControls;
    private View scrollControls, appBarLayout, terminalToolbar, layoutCommandInput;
    private int lastImeBottom = 0;
    private int historyIndex = -1;
    private String historyDraft = "";
    private volatile File operationWorkingDir;
    private volatile String miniproNotificationText;

    // Control de reintentos de anuncios. Un "No fill" no se reintenta: repetir
    // la petición sin inventario solo empeora la entrega (mismo criterio que
    // Flash SPI Tool v1.9.25).
    private static final int MAX_BANNER_RETRIES = 1;
    private static final long BANNER_RETRY_DELAY_MS = 5_000L;
    private final Handler adsHandler = new Handler(Looper.getMainLooper());
    private int bannerRetryCount = 0;
    private boolean nativeAdLoading = false;

    // Terminal Log Buffering with Carriage Return (\r) Overwrite Handling
    private final List<StringBuilder> consoleLines = new ArrayList<>();
    private int currentLineIndex = -1;
    private boolean cursorAtStartOfLine = false;
    private final Handler logHandler = new Handler(Looper.getMainLooper());
    private boolean isLogUpdatePending = false;

    private boolean isScrollAtBottom() {
        if (scrollLog == null || tvLog == null) return true;
        int scrollY = scrollLog.getScrollY();
        int scrollHeight = scrollLog.getHeight();
        int contentHeight = tvLog.getHeight();
        if (contentHeight == 0) return true;
        return (scrollY + scrollHeight) >= (contentHeight - 100);
    }

    private final Runnable logUpdater = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) {
                isLogUpdatePending = false;
                return;
            }
            String fullLogs;
            synchronized (consoleLines) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < consoleLines.size(); i++) {
                    if (i > 0) sb.append("\n");
                    sb.append(consoleLines.get(i).toString());
                }
                fullLogs = sb.toString();
                isLogUpdatePending = false;
            }

            final boolean wasAtBottom = isScrollAtBottom();
            final int scrollY = scrollLog != null ? scrollLog.getScrollY() : 0;

            tvLog.setText(fullLogs);

            boolean shouldScrollToBottom = wasAtBottom;
            if (miniproExecutor != null && miniproExecutor.isRunning()) {
                shouldScrollToBottom = true;
            }

            if (scrollLog != null) {
                if (shouldScrollToBottom) {
                    scrollLog.post(() -> scrollLog.fullScroll(ScrollView.FOCUS_DOWN));
                } else {
                    scrollLog.post(() -> scrollLog.setScrollY(scrollY));
                }
            }
        }
    };

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private volatile boolean hasReadData = false;
    private volatile String lastReadFile = "rom.bin";
    private final List<String> currentOutputLines = new ArrayList<>();

    // Pro / billing
    private BillingManager billingManager;
    private ProPassManager proPassManager;
    private final Handler proHandler = new Handler(Looper.getMainLooper());
    private String pendingReportText;
    private boolean wasProActive = false;
    private Menu optionsMenu;

    private final Runnable proTicker = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) return;
            if (proPassManager != null && proPassManager.hasActiveProPass()) {
                if (optionsMenu != null) {
                    MenuItem proItem = optionsMenu.findItem(R.id.action_pro_mode);
                    if (proItem != null) {
                        actualizarProItemView(proItem);
                    }
                }
                proHandler.postDelayed(this, 1000L);
            } else {
                applyProState();
            }
        }
    };

    private final ActivityResultLauncher<String> reportSaveLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("text/plain"),
            uri -> {
                if (uri != null) savePendingReport(uri);
            });

    private static final String[] SUPPORTED_DEVICES = {
            "TL866II+", "TL866A", "TL866CS", "T48", "T56", "T76", "Logic"
    };

    // Activity Result Launchers
    private final ActivityResultLauncher<Intent> fileOpenLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    if (uri != null) {
                        importFile(uri);
                    }
                }
            });

    private final ActivityResultLauncher<Intent> fileSaveLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    if (uri != null) {
                        try {
                            getContentResolver().takePersistableUriPermission(uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                    .putString(KEY_EXPORT_URI, uri.toString()).apply();
                        } catch (Exception ignored) {}
                        exportFileToUri(uri);
                    }
                }
            });

    private final ActivityResultLauncher<Intent> directoryPickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri treeUri = result.getData().getData();
                    if (treeUri != null) {
                        try {
                            getContentResolver().takePersistableUriPermission(treeUri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                    .putString(KEY_EXPORT_URI, treeUri.toString())
                                    .putString(KEY_WORKING_DIR, treeUri.toString()).apply();
                            log(getString(R.string.str_export_dir_saved));
                        } catch (Exception e) {
                            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                    .putString(KEY_EXPORT_URI, treeUri.toString())
                                    .putString(KEY_WORKING_DIR, treeUri.toString()).apply();
                            log(getString(R.string.str_export_dir_no_persist));
                        }
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Pantalla completa inmersiva, igual que PIC k150.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getWindow().getAttributes().layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(androidx.core.content.ContextCompat.getColor(this, R.color.primary));
        }
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }

        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) {
            setSupportActionBar(toolbar);
        }
        ocultarBarrasSistema();

        // Find Views
        layoutLoading = findViewById(R.id.layoutLoading);
        layoutMainUI = findViewById(R.id.layoutMainUI);
        tvLoadingText = findViewById(R.id.tvLoadingText);
        tvStatus = findViewById(R.id.tvStatus);
        tvLog = findViewById(R.id.tvLog);
        scrollLog = findViewById(R.id.scrollLog);
        tvOperationStatus = findViewById(R.id.tvOperationStatus);
        spinnerDevices = findViewById(R.id.spinnerDevices);

        btnSearchChip = findViewById(R.id.btnSearchChip);
        btnAutodetectChip = findViewById(R.id.btnAutodetectChip);
        btnConnect = findViewById(R.id.btnConnect);
        btnVerify = findViewById(R.id.btnVerify);
        btnRead = findViewById(R.id.btnRead);
        btnWrite = findViewById(R.id.btnWrite);
        btnImport = findViewById(R.id.btnImport);
        btnExport = findViewById(R.id.btnExport);
        btnQuickClear = findViewById(R.id.btnQuickClear);
        btnEraseChip = findViewById(R.id.btnEraseChip);
        etChipModel = findViewById(R.id.etChipModel);
        bannerContainer = findViewById(R.id.bannerContainer);
        nativeAdCard = findViewById(R.id.nativeAdCard);
        nativeAdView = findViewById(R.id.nativeAdView);

        appBarLayout = findViewById(R.id.appBarLayout);
        layoutControls = findViewById(R.id.layoutControls);
        scrollControls = findViewById(R.id.scrollControls);
        terminalToolbar = findViewById(R.id.terminalToolbar);
        layoutCommandInput = findViewById(R.id.layoutCommandInput);
        etCommand = findViewById(R.id.etCommand);
        tvPrompt = findViewById(R.id.tvPrompt);
        btnSend = findViewById(R.id.btnSend);
        btnAbort = findViewById(R.id.btnAbort);
        btnToggleControls = findViewById(R.id.btnToggleControls);
        btnHistoryPrev = findViewById(R.id.btnHistoryPrev);
        btnHistoryNext = findViewById(R.id.btnHistoryNext);
        btnArrowLeft = findViewById(R.id.btnArrowLeft);
        btnArrowRight = findViewById(R.id.btnArrowRight);
        btnTab = findViewById(R.id.btnTab);
        btnDelete = findViewById(R.id.btnDelete);
        btnPaste = findViewById(R.id.btnPaste);
        btnCopyLog = findViewById(R.id.btnCopyLog);
        btnTerminalClear = findViewById(R.id.btnTerminalClear);

        View vistaPrincipal = findViewById(R.id.main);
        if (vistaPrincipal != null) {
            aplicarWindowInsets(vistaPrincipal);
        }

        initPro();

        initAds();

        // Restore saved chip model
        String savedChip = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_SELECTED_CHIP, "");
        if (savedChip != null && !savedChip.isEmpty()) {
            etChipModel.setText(savedChip);
        }

        etChipModel.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                saveSelectedChip(s.toString().trim());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        // Setup Device Spinner with Custom Item Layouts
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                R.layout.custom_spinner_item, SUPPORTED_DEVICES);
        adapter.setDropDownViewResource(R.layout.custom_spinner_dropdown_item);
        spinnerDevices.setAdapter(adapter);

        // Restore saved programmer model
        String savedDevice = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_SELECTED_DEVICE, SUPPORTED_DEVICES[0]);
        for (int i = 0; i < SUPPORTED_DEVICES.length; i++) {
            if (SUPPORTED_DEVICES[i].equalsIgnoreCase(savedDevice)) {
                spinnerDevices.setSelection(i);
                break;
            }
        }

        spinnerDevices.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < SUPPORTED_DEVICES.length) {
                    saveSelectedDevice(SUPPORTED_DEVICES[position]);
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        // Initialize USB Controller
        usbController = new UsbController(this, new UsbController.Callback() {
            @Override
            public void log(String message) {
                MainActivity.this.log(message);
            }

            @Override
            public void onDeviceConnected(String deviceName, int fd, String vidPid, boolean isRecognized, String autoProgrammer) {
                runOnUiThread(() -> {
                    tvStatus.setText(getString(R.string.str_status_usb_connected, deviceName));
                    MainActivity.this.log(getString(R.string.str_usb_permission_granted, fd));
                    MainActivity.this.log(getString(R.string.str_connected_usb_vid_pid, vidPid));

                    // Pasar FD al entorno nativo de libusb
                    setUsbFd(fd);

                    if (UsbController.isBootloader(vidPid)) {
                        programmerInBootloader = true;
                        MainActivity.this.log(getString(R.string.str_bootloader_detected));
                        new AlertDialog.Builder(MainActivity.this)
                                .setCustomTitle(createCustomDialogTitle(getString(R.string.str_bootloader_title)))
                                .setMessage(R.string.str_bootloader_message)
                                .setPositiveButton(R.string.str_cerrar, null)
                                .show();
                        btnAutodetectChip.setEnabled(false);
                        btnVerify.setEnabled(false);
                        btnRead.setEnabled(false);
                        btnWrite.setEnabled(false);
                        btnEraseChip.setEnabled(false);
                        return;
                    }
                    programmerInBootloader = false;

                    if (isRecognized && autoProgrammer != null) {
                        MainActivity.this.log(getString(R.string.str_device_recognized, autoProgrammer));
                        for (int i = 0; i < SUPPORTED_DEVICES.length; i++) {
                            if (SUPPORTED_DEVICES[i].equalsIgnoreCase(autoProgrammer)) {
                                spinnerDevices.setSelection(i);
                                saveSelectedDevice(SUPPORTED_DEVICES[i]);
                                break;
                            }
                        }
                    } else {
                        MainActivity.this.log("════════════════════════════════════════");
                        if (UsbController.UNSUPPORTED_USB_MAP.containsKey(vidPid)) {
                            MainActivity.this.log(getString(R.string.str_warn_unsupported_programmer, UsbController.UNSUPPORTED_USB_MAP.get(vidPid)));
                        } else {
                            MainActivity.this.log(getString(R.string.str_warn_unrecognized_usb));
                        }
                        MainActivity.this.log("════════════════════════════════════════");
                    }

                    btnAutodetectChip.setEnabled(true);
                    btnVerify.setEnabled(true);
                    btnRead.setEnabled(true);
                    btnWrite.setEnabled(true);
                    btnEraseChip.setEnabled(true);

                    // a466:0a53 es compartido por TL866II+, T48 y T56: preguntar
                    // a minipro el modelo real tras conceder el permiso USB.
                    if (!UsbController.UNSUPPORTED_USB_MAP.containsKey(vidPid)) {
                        probeProgrammerModel();
                    }
                });
            }

            @Override
            public void onDeviceConnectionFailed(String deviceName) {
                MainActivity.this.log(getString(R.string.str_usb_connection_failed, deviceName));
            }

            @Override
            public void onDeviceDisconnected() {
                runOnUiThread(() -> {
                    programmerInBootloader = false;
                    tvStatus.setText(getString(R.string.str_estado_usb_desc));
                    clearUsbFd();
                    btnAutodetectChip.setEnabled(false);
                    btnVerify.setEnabled(false);
                    btnRead.setEnabled(false);
                    btnWrite.setEnabled(false);
                    btnEraseChip.setEnabled(false);
                    MainActivity.this.log(getString(R.string.str_usb_disconnected));
                });
            }
        });

        // Initialize MiniPro Executor
        miniproCallback = new MiniproExecutor.Callback() {
            @Override
            public void log(String message) {
                MainActivity.this.log(message);
            }

            @Override
            public void onProcessOutput(String chunk) {
                MainActivity.this.logRaw(chunk);
                synchronized (currentOutputLines) {
                    currentOutputLines.add(chunk);
                }
            }

            @Override
            public void onProcessStarted() {
                synchronized (currentOutputLines) {
                    currentOutputLines.clear();
                }
                runOnUiThread(() -> {
                    if (btnAbort != null) btnAbort.setVisibility(View.VISIBLE);
                });
            }

            @Override
            public void onProcessFinished(int exitCode, String[] args) {
                MiniproOperationService.stop(MainActivity.this.getApplicationContext());
                runOnUiThread(() -> {
                    if (btnAbort != null) btnAbort.setVisibility(View.GONE);
                });

                if (exitCode != 0) {
                    maybeLogMiniproHint();
                }

                handleProgrammerProbeResult(exitCode, args);

                if (exitCode == 0) {
                    for (int i = 0; i < args.length; i++) {
                        if ("-r".equals(args[i]) && i + 1 < args.length) {
                            String rawOut = args[i + 1];
                            File outFile = new File(rawOut);
                            if (!outFile.isAbsolute()) {
                                File base = (operationWorkingDir != null
                                        && operationWorkingDir.isDirectory())
                                        ? operationWorkingDir : getFilesDir();
                                outFile = new File(base, rawOut);
                            }
                            String rel = toWorkspaceRelative(outFile);
                            lastReadFile = (rel != null && !rel.isEmpty()) ? rel : rawOut;
                            hasReadData = true;
                            SharedPreferences.Editor editor = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
                            editor.putString("bios_source", getString(R.string.str_read_from_chip, getSelectedChip()));
                            editor.putString(KEY_LAST_READ_FILE, lastReadFile);
                            editor.apply();
                            break;
                        }
                    }

                    // Autodetección (-a)
                    boolean isAutodetect = false;
                    for (String arg : args) {
                        if ("-a".equals(arg) || "-d".equals(arg)) {
                            isAutodetect = true;
                            break;
                        }
                    }
                    if (isAutodetect) {
                        String foundChip = null;
                        boolean foundAutodetectLine = false;
                        synchronized (currentOutputLines) {
                            for (String line : currentOutputLines) {
                                if (line.contains("Autodetecting device") || line.contains("Found")) {
                                    foundAutodetectLine = true;
                                    continue;
                                }
                                if (foundAutodetectLine) {
                                    String trimmed = line.trim();
                                    if (!trimmed.isEmpty() && !trimmed.contains("device(s) found") && !trimmed.contains("Error")) {
                                        int atIdx = trimmed.indexOf('@');
                                        foundChip = atIdx > 0 ? trimmed.substring(0, atIdx) : trimmed;
                                        break;
                                    }
                                }
                            }
                        }
                        if (foundChip != null) {
                            final String chipToSet = foundChip;
                            runOnUiThread(() -> {
                                etChipModel.setText(chipToSet);
                                ChipDatabase.addRecentChip(MainActivity.this, chipToSet);
                                saveSelectedChip(chipToSet);
                                MainActivity.this.log(getString(R.string.str_chip_detected_configured, chipToSet));
                            });
                        }
                    }
                }
            }
        };
        miniproExecutor = new MiniproExecutor(this, miniproCallback);

        setupLogCopySupport();
        setupTerminalControls();
        applyDemoModeIfNeeded();

        log(getString(R.string.str_app_started));
        log("EEPROM Flasher v" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")");

        // Runtime & Asset Initialization
        int currentVersion = getVersionCode();
        int lastVersion = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_LAST_VERSION, -1);
        boolean assetsReady = AssetHelper.areAssetsExtracted(getApplicationContext());
        boolean skipLoading = assetsReady && (currentVersion == lastVersion);

        if (skipLoading) {
            layoutMainUI.setVisibility(View.VISIBLE);
            layoutLoading.setVisibility(View.GONE);
            log(getString(R.string.str_system_ready));

            executor.execute(() -> {
                File buggedDir = new File(getFilesDir(), "usr/usr");
                if (buggedDir.exists()) deleteRecursively(buggedDir);
                AssetHelper.ensureRuntimeReady(getApplicationContext());
            });
        } else {
            layoutMainUI.setVisibility(View.GONE);
            layoutLoading.setVisibility(View.VISIBLE);

            executor.execute(() -> {
                File buggedDir = new File(getFilesDir(), "usr/usr");
                if (buggedDir.exists()) deleteRecursively(buggedDir);

                boolean wasExtracted = AssetHelper.areAssetsExtracted(getApplicationContext());
                if (!wasExtracted) {
                    runOnUiThread(() -> tvLoadingText.setText(R.string.str_extracting_libs));
                } else {
                    runOnUiThread(() -> tvLoadingText.setText(R.string.str_verifying_dependencies));
                }

                boolean runtimeReady = AssetHelper.ensureRuntimeReady(getApplicationContext());

                runOnUiThread(() -> {
                    layoutLoading.setVisibility(View.GONE);
                    layoutMainUI.setVisibility(View.VISIBLE);

                    if (!wasExtracted) {
                        log(getString(R.string.str_log_new_install));
                        log(getString(R.string.str_log_preparing_resources));
                    } else {
                        log(getString(R.string.str_log_update_detected, lastVersion, currentVersion));
                        log(getString(R.string.str_log_verifying_resources));
                    }

                    logRuntimeInfo();

                    if (!runtimeReady) {
                        log(getString(R.string.str_log_warn_dependencies_failed));
                    } else {
                        log(wasExtracted ?
                                getString(R.string.str_log_resources_verified) :
                                getString(R.string.str_log_assets_copied));
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putInt(KEY_LAST_VERSION, currentVersion).apply();
                    }

                    logHandler.removeCallbacks(logUpdater);
                    logUpdater.run();
                });
            });
        }

        // Register USB receiver
        usbController.registerReceiver();

        // ────────── Button Listeners ─────────────────────────────────────────

        btnConnect.setOnClickListener(v -> usbController.searchAndRequestDevice());

        btnSearchChip.setOnClickListener(v -> showChipSelectorDialog());

        btnAutodetectChip.setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setCustomTitle(createCustomDialogTitle(getString(R.string.str_autodetect_title)))
                    .setMessage(R.string.str_autodetect_message)
                    .setPositiveButton(R.string.str_autodetect_spi, (dialog, which) -> {
                        log(getString(R.string.str_starting_autodetect));
                        executeMinipro("-a", "8");
                    })
                    .setNeutralButton(R.string.str_open_catalog, (dialog, which) -> showChipSelectorDialog())
                    .setNegativeButton(R.string.str_cancelar, null)
                    .show();
        });

        btnVerify.setOnClickListener(v -> {
            String chip = getSelectedChip();
            if (chip.isEmpty()) {
                log(getString(R.string.str_err_specify_chip));
                return;
            }
            File f = new File(getFilesDir(), "rom.bin");
            if (!f.exists() || f.length() == 0) {
                log(getString(R.string.str_err_no_rom_loaded));
                return;
            }
            executeMinipro("-p", chip, "-m", "rom.bin");
        });

        btnRead.setOnClickListener(v -> {
            String chip = getSelectedChip();
            if (chip.isEmpty()) {
                log(getString(R.string.str_err_specify_chip));
                return;
            }
            executeMinipro("-p", chip, "-r", "rom.bin");
        });

        btnWrite.setOnClickListener(v -> {
            String chip = getSelectedChip();
            if (chip.isEmpty()) {
                log(getString(R.string.str_err_specify_chip));
                return;
            }
            File f = new File(getFilesDir(), "rom.bin");
            if (!f.exists() || f.length() == 0) {
                log(getString(R.string.str_err_no_rom_loaded));
                return;
            }
            executeMinipro("-p", chip, "-w", "rom.bin");
        });

        btnImport.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            applyInitialWorkingUri(intent);
            try {
                fileOpenLauncher.launch(intent);
            } catch (android.content.ActivityNotFoundException e) {
                Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                fallback.addCategory(Intent.CATEGORY_OPENABLE);
                fallback.setType("*/*");
                try {
                    fileOpenLauncher.launch(fallback);
                } catch (android.content.ActivityNotFoundException e2) {
                    Toast.makeText(this, R.string.str_no_file_manager, Toast.LENGTH_LONG).show();
                }
            }
        });

        btnExport.setOnClickListener(v -> {
            if (!hasReadData) {
                log(getString(R.string.str_err_no_data_read));
                log(getString(R.string.str_use_read_chip_first));
                return;
            }
            File sourceFile = new File(getFilesDir(), lastReadFile);
            if (!sourceFile.exists()) {
                log(getString(R.string.str_file_not_found, lastReadFile));
                return;
            }
            String exportName = lastReadFile.equals("rom.bin") ? "dump_backup.bin" : lastReadFile;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/octet-stream");
            intent.putExtra(Intent.EXTRA_TITLE, exportName);
            applyInitialWorkingUri(intent);
            try {
                fileSaveLauncher.launch(intent);
            } catch (android.content.ActivityNotFoundException e) {
                Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                fallback.addCategory(Intent.CATEGORY_OPENABLE);
                fallback.setType("application/octet-stream");
                fallback.putExtra(Intent.EXTRA_TITLE, exportName);
                try {
                    fileSaveLauncher.launch(fallback);
                } catch (android.content.ActivityNotFoundException e2) {
                    Toast.makeText(this, R.string.str_no_file_manager, Toast.LENGTH_LONG).show();
                }
            }
        });

        btnEraseChip.setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setCustomTitle(createCustomDialogTitle(getString(R.string.str_confirm_erase_title)))
                    .setMessage(R.string.str_confirm_erase_msg)
                    .setPositiveButton(R.string.str_yes_erase, (dialog, which) -> {
                        String chip = getSelectedChip();
                        if (chip.isEmpty()) {
                            log(getString(R.string.str_err_specify_chip));
                            return;
                        }
                        executeMinipro("-p", chip, "-E");
                    })
                    .setNegativeButton(R.string.str_cancelar, null)
                    .show();
        });

        btnQuickClear.setOnClickListener(v -> clearTransientRomState(true));
    }

    // ────────── Pro / Billing / Vault ───────────────────────────────────────

    private void initPro() {
        proPassManager = new ProPassManager(this);
        proPassManager.setOnPassRestoredListener(expire -> runOnUiThread(this::applyProState));

        billingManager = new BillingManager(this, new BillingManager.BillingListener() {
            @Override
            public void onProStatusChanged(boolean isProPurchased) {
                runOnUiThread(MainActivity.this::applyProState);
            }

            @Override
            public void onPurchaseSuccess(String productId) {
                runOnUiThread(() -> {
                    applyProState();
                    log(getString(R.string.pro_activated_log));
                });
            }

            @Override
            public void onBillingError(String errorMessage) {
                log("[BILLING] " + errorMessage);
            }
        });

        wasProActive = isProActive();
        applyProState();
    }

    private boolean isProActive() {
        return proPassManager != null && proPassManager.isProActive(billingManager);
    }

    private void applyProState() {
        if (isFinishing() || isDestroyed()) return;

        boolean pro = isProActive();
        if (pro) {
            destroyBanner();
            destroyNativeAd();
            InterstitialAdManager.clear();
        } else if (billingManager != null && !billingManager.isProPurchased()
                && ConsentManager.canRequestAds()) {
            loadBannerAd();
            loadNativeAd();
        }

        invalidateOptionsMenu();
        proHandler.removeCallbacks(proTicker);
        if (proPassManager != null && proPassManager.hasActiveProPass()) {
            proHandler.postDelayed(proTicker, 1000L);
        }

        if (pro != wasProActive) {
            log(getString(pro ? R.string.pro_activated_log : R.string.pro_expired_log));
            wasProActive = pro;
        }
    }

    private void showProDialog() {
        showProDialog(null);
    }

    private void showProDialog(Runnable onUnlocked) {
        if (billingManager != null && billingManager.isProPurchased()) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.pro_permanent_active_title)
                    .setMessage(R.string.pro_permanent_active_desc)
                    .setPositiveButton(R.string.str_cerrar, null)
                    .show();
            if (onUnlocked != null) onUnlocked.run();
            return;
        }
        // El diálogo Pro ocupa casi toda la pantalla y tapa el banner: se
        // oculta mientras está abierto y se restaura al cerrarlo.
        hideBannerForOverlay();
        ProAccessDialog.show(this, billingManager, proPassManager, () -> {
            applyProState();
            log(getString(R.string.pro_activated_log));
            if (onUnlocked != null) onUnlocked.run();
        }, dialog -> restoreBannerAfterOverlay());
    }

    private void handleProFeature(Runnable onGranted) {
        if (isProActive()) {
            onGranted.run();
        } else {
            showProDialog(onGranted);
        }
    }

    private File getCurrentDumpFile() {
        String name = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_LAST_READ_FILE, "rom.bin");
        File file = new File(getFilesDir(), name != null ? name : "rom.bin");
        if (!file.exists()) {
            file = new File(getFilesDir(), "rom.bin");
        }
        return file;
    }

    private void showVaultDialog() {
        if (!isProActive()) {
            showProDialog();
            return;
        }
        String chip = getSelectedChip();
        VaultDialog.show(this,
                SafetyVaultManager.getInstance(this),
                new File(getFilesDir(), "rom.bin"),
                chip.isEmpty() ? "EEPROM" : chip,
                new VaultDialog.Listener() {
                    @Override
                    public void onRomRestored(@NonNull SafetyVaultManager.VaultBackup backup) {
                        hasReadData = true;
                        lastReadFile = "rom.bin";
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putString(KEY_LAST_READ_FILE, "rom.bin")
                                .putString("bios_source", getString(
                                        R.string.vault_restored, backup.getFile().getName()))
                                .apply();
                        log(getString(R.string.vault_restored_to_rom,
                                backup.getFile().getName()));
                    }

                    @Override
                    public void onSnapshotCreated(@NonNull SafetyVaultManager.VaultBackup backup) {
                        log(getString(R.string.vault_created, backup.getFile().getName()));
                    }
                });
    }

    private void showCurrentIntegrity() {
        if (!isProActive()) {
            showProDialog();
            return;
        }
        File file = getCurrentDumpFile();
        if (!file.exists() || file.length() == 0L) {
            Toast.makeText(this, getString(R.string.str_err_no_data_visualize),
                    Toast.LENGTH_LONG).show();
            return;
        }
        IntegrityDialog.show(this, file.getName(), file);
    }

    private void showTechnicalReport() {
        if (!isProActive()) {
            showProDialog();
            return;
        }
        final File file = getCurrentDumpFile();
        if (!file.exists() || file.length() == 0L) {
            Toast.makeText(this, getString(R.string.str_err_no_data_visualize),
                    Toast.LENGTH_LONG).show();
            return;
        }

        Toast.makeText(this, getString(R.string.report_preparing), Toast.LENGTH_SHORT).show();
        final String chip = getSelectedChip();
        final String source = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString("bios_source", "");
        final android.content.Context appContext = getApplicationContext();

        new Thread(() -> {
            String report = null;
            String error = null;
            try {
                report = TechnicalReport.generate(appContext, file, chip, source);
            } catch (Exception e) {
                error = e.getMessage();
            }
            final String body = report;
            final String failure = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (body == null) {
                    Toast.makeText(this,
                            getString(R.string.report_save_error, failure),
                            Toast.LENGTH_LONG).show();
                    return;
                }
                final String suggested = buildReportFileName(chip);
                ReportDialog.show(this, getString(R.string.report_title_technical), body,
                        () -> {
                            pendingReportText = body;
                            reportSaveLauncher.launch(suggested);
                        });
            });
        }, "TechnicalReport").start();
    }

    private String buildReportFileName(String chip) {
        String safeChip = chip == null ? "" : chip.replaceAll("[^a-zA-Z0-9_.-]", "_");
        if (safeChip.isEmpty()) safeChip = "dump";
        String date = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        return "eeprom_report_" + safeChip + "_" + date + ".txt";
    }

    private void savePendingReport(Uri uri) {
        if (pendingReportText == null) return;
        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IllegalStateException(getString(R.string.str_err_open_file));
            out.write(pendingReportText.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.flush();
            Toast.makeText(this,
                    getString(R.string.report_saved, uri.getLastPathSegment()),
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.report_save_error, e.getMessage()),
                    Toast.LENGTH_LONG).show();
        } finally {
            pendingReportText = null;
        }
    }

    private String detectVaultOperation(String[] args) {
        boolean read = false;
        boolean write = false;
        boolean erase = false;
        for (String arg : args) {
            if ("-r".equals(arg) || "--read".equals(arg)) read = true;
            else if ("-w".equals(arg) || "--write".equals(arg)) write = true;
            else if ("-E".equals(arg) || "--erase".equals(arg)) erase = true;
        }
        if (write) return "write";
        if (erase) return "erase";
        if (read) return "read";
        return null;
    }

    private void autoSnapshot(String operation, String chip) {
        try {
            File rom = new File(getFilesDir(), "rom.bin");
            if (!rom.exists() || rom.length() == 0L) return;

            String name = chip == null || chip.isEmpty() ? "EEPROM" : chip;
            SafetyVaultManager.VaultBackup backup =
                    SafetyVaultManager.getInstance(getApplicationContext())
                            .createSnapshotIfChanged(rom, name + "_" + operation);
            if (backup != null) {
                log(getString(R.string.vault_snapshot_auto_log, backup.getFile().getName()));
            }
        } catch (Exception e) {
            log(getString(R.string.vault_snapshot_failed_log, e.getMessage()));
        }
    }

    // ────────── Menu ─────────────────────────────────────────────────────────

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        this.optionsMenu = menu;
        getMenuInflater().inflate(R.menu.main_menu, menu);
        MenuItem proItem = menu.findItem(R.id.action_pro_mode);
        if (proItem != null) {
            View actionView = proItem.getActionView();
            if (actionView != null) {
                actionView.setOnClickListener(v -> onOptionsItemSelected(proItem));
            }
        }
        return true;
    }

    private void actualizarProItemView(MenuItem proItem) {
        if (proItem == null) return;
        View actionView = proItem.getActionView();
        TextView tvTimer = actionView != null ? actionView.findViewById(R.id.tv_pro_timer) : null;

        if (billingManager != null && billingManager.isProPurchased()) {
            proItem.setTitle(R.string.menu_pro_permanent);
            if (tvTimer != null) {
                tvTimer.setVisibility(View.VISIBLE);
                tvTimer.setText(getString(R.string.menu_pro_permanent));
            }
        } else if (proPassManager != null && proPassManager.hasActiveProPass()) {
            String timerStr = proPassManager.getTiempoRestanteFormateado();
            proItem.setTitle(getString(R.string.menu_pro_timer, timerStr));
            if (tvTimer != null) {
                tvTimer.setVisibility(View.VISIBLE);
                tvTimer.setText(getString(R.string.menu_pro_timer, timerStr));
            }
        } else {
            proItem.setTitle(R.string.menu_pro_mode);
            if (tvTimer != null) {
                tvTimer.setVisibility(View.GONE);
            }
        }
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        this.optionsMenu = menu;
        MenuItem privacyItem = menu.findItem(R.id.action_privacy_options);
        if (privacyItem != null) {
            privacyItem.setVisible(ConsentManager.isPrivacyOptionsRequired());
        }

        MenuItem proItem = menu.findItem(R.id.action_pro_mode);
        if (proItem != null) {
            actualizarProItemView(proItem);
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_pro_mode) {
            showProDialog();
            return true;
        } else if (id == R.id.action_vault) {
            handleProFeature(this::showVaultDialog);
            return true;
        } else if (id == R.id.action_integrity) {
            handleProFeature(this::showCurrentIntegrity);
            return true;
        } else if (id == R.id.action_technical_report) {
            handleProFeature(this::showTechnicalReport);
            return true;
        } else if (id == R.id.action_hex_viewer) {
            // Igual que C-PIC: se pide el intersticial al abrir el visor. El
            // usuario tarda unos segundos en leer el HEX y el anuncio llega
            // listo; el gestor lo conserva aunque esta Activity quede en pausa.
            if (!isProActive()) {
                InterstitialAdManager.preload(this);
            }
            startActivity(new Intent(this, HexViewerActivity.class));
            return true;
        } else if (id == R.id.action_hex_diff) {
            startActivity(new Intent(this, HexDiffActivity.class));
            return true;
        } else if (id == R.id.action_pinouts) {
            showPinoutsDialog();
            return true;
        } else if (id == R.id.action_select_dir) {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            applyInitialWorkingUri(intent);
            try {
                directoryPickerLauncher.launch(intent);
            } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(this, R.string.str_no_file_manager, Toast.LENGTH_LONG).show();
            }
            return true;
        } else if (id == R.id.action_about) {
            showAboutDialog();
            return true;
        } else if (id == R.id.action_policy) {
            startActivity(new Intent(this, PolicyActivity.class));
            return true;
        } else if (id == R.id.action_privacy_options) {
            ConsentManager.showPrivacyOptionsForm(
                    this,
                    error -> {
                        if (error != null) {
                            Toast.makeText(
                                            this,
                                            getString(R.string.privacy_options_error),
                                            Toast.LENGTH_SHORT)
                                    .show();
                        }
                        onConsentChanged();
                    });
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void applyInitialWorkingUri(Intent intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        String savedDir = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_WORKING_DIR, null);
        if (savedDir != null && !savedDir.isEmpty()) {
            intent.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                    Uri.parse(savedDir));
        }
    }

    // ────────── Chip Selection Dialog & Search ───────────────────────────────

    private void showChipSelectorDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View dialogView = LayoutInflater.from(this).inflate(R.layout.custom_spinner_dropdown_item, null);

        // Crear vista personalizada programática limpia
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);
        layout.setBackgroundColor(0xFF12141D);

        // Barra de búsqueda
        EditText searchBox = new EditText(this);
        searchBox.setHint(R.string.str_buscar_chip_hint);
        searchBox.setHintTextColor(0xFF757575);
        searchBox.setTextColor(0xFFFFFFFF);
        searchBox.setBackgroundResource(R.drawable.bg_input_field);
        searchBox.setPadding(pad, pad / 2, pad, pad / 2);
        searchBox.setTextSize(14f);
        layout.addView(searchBox);

        // Botones de acción en diálogo (Manual + Buscar en MiniPro)
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lpRow = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lpRow.setMargins(0, pad / 2, 0, pad / 2);
        btnRow.setLayoutParams(lpRow);

        Button btnAddManual = new Button(this);
        btnAddManual.setText(R.string.str_agregar_chip_manual);
        btnAddManual.setTextSize(11f);
        btnAddManual.setBackgroundColor(0xFF1565C0);
        btnAddManual.setTextColor(0xFFFFFFFF);
        LinearLayout.LayoutParams lpBtnManual = new LinearLayout.LayoutParams(
                0, (int) (38 * getResources().getDisplayMetrics().density), 1f);
        lpBtnManual.setMarginEnd((int) (4 * getResources().getDisplayMetrics().density));
        btnRow.addView(btnAddManual, lpBtnManual);

        Button btnSearchMinipro = new Button(this);
        btnSearchMinipro.setText(R.string.str_buscar_minipro_oficial);
        btnSearchMinipro.setTextSize(11f);
        btnSearchMinipro.setBackgroundColor(0xFF00897B);
        btnSearchMinipro.setTextColor(0xFFFFFFFF);
        LinearLayout.LayoutParams lpBtnSearch = new LinearLayout.LayoutParams(
                0, (int) (38 * getResources().getDisplayMetrics().density), 1f);
        btnRow.addView(btnSearchMinipro, lpBtnSearch);

        layout.addView(btnRow);

        // Lista de chips
        ListView listView = new ListView(this);
        List<String> allChips = new ArrayList<>();
        List<String> recentChips = ChipDatabase.getRecentChips(this);
        if (!recentChips.isEmpty()) {
            allChips.addAll(recentChips);
        }
        List<String> customChips = ChipDatabase.getCustomChips(this);
        for (String c : customChips) {
            if (!allChips.contains(c)) allChips.add(c);
        }
        for (String c : ChipDatabase.getAllPredefinedChips()) {
            if (!allChips.contains(c)) allChips.add(c);
        }

        final List<String> currentFiltered = new ArrayList<>(allChips);
        ArrayAdapter<String> chipAdapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_1, currentFiltered) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(0xFFECEFF1);
                tv.setTextSize(14f);
                tv.setBackgroundColor(0xFF1C2234);
                int p = (int) (10 * getResources().getDisplayMetrics().density);
                tv.setPadding(p, p, p, p);
                return tv;
            }
        };
        listView.setAdapter(chipAdapter);
        layout.addView(listView, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 600));

        AlertDialog dialog = builder
                .setCustomTitle(createCustomDialogTitle(getString(R.string.str_seleccionar_chip_dialog_title)))
                .setView(layout)
                .setNegativeButton(R.string.str_cerrar, null)
                .create();

        // Filtro en tiempo real
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().trim().toUpperCase();
                currentFiltered.clear();
                if (query.isEmpty()) {
                    currentFiltered.addAll(allChips);
                } else {
                    String queryNormalized = query.replace('O', '0');
                    for (String chip : allChips) {
                        String upperChip = chip.toUpperCase();
                        if (upperChip.contains(query) || upperChip.contains(queryNormalized)) {
                            currentFiltered.add(chip);
                        }
                    }
                }
                chipAdapter.notifyDataSetChanged();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        // Selección de chip
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < currentFiltered.size()) {
                String selected = currentFiltered.get(position);
                etChipModel.setText(selected);
                ChipDatabase.addRecentChip(this, selected);
                saveSelectedChip(selected);
                log(getString(R.string.str_chip_configured, selected));
                dialog.dismiss();
            }
        });

        // Botón Agregar Manual
        btnAddManual.setOnClickListener(v -> {
            dialog.dismiss();
            showAddManualChipDialog();
        });

        // Botón Buscar en Base de Datos Oficial de MiniPro (-L)
        btnSearchMinipro.setOnClickListener(v -> {
            String query = searchBox.getText() != null ? searchBox.getText().toString().trim().toUpperCase() : "";
            dialog.dismiss();
            String prog = getMiniproProgrammerFlag();
            if (query.isEmpty()) {
                log(getString(R.string.str_search_minipro_db_log, "* [" + prog + "]"));
                executeMinipro("-q", prog, "-l");
            } else {
                log(getString(R.string.str_search_minipro_db_log, query + " [" + prog + "]"));
                executeMinipro("-q", prog, "-L", query);
            }
        });

        dialog.show();
    }

    private void showAddManualChipDialog() {
        EditText input = new EditText(this);
        input.setHint(R.string.str_chip_manual_hint);
        input.setHintTextColor(0xFF757575);
        input.setTextColor(0xFFFFFFFF);
        input.setBackgroundResource(R.drawable.bg_input_field);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setCustomTitle(createCustomDialogTitle(getString(R.string.str_chip_manual_title)))
                .setView(input)
                .setPositiveButton(R.string.str_guardar, (dialog, which) -> {
                    String chip = input.getText().toString().trim().toUpperCase();
                    if (!chip.isEmpty()) {
                        ChipDatabase.addCustomChip(this, chip);
                        etChipModel.setText(chip);
                        saveSelectedChip(chip);
                        log(getString(R.string.str_custom_chip_added, chip));
                    }
                })
                .setNegativeButton(R.string.str_cancelar, null)
                .show();
    }

    // ────────── Pinouts Dialog ───────────────────────────────────────────────

    private void showPinoutsDialog() {
        String[] options = {
                getString(R.string.str_pinout_opt_zif40),
                getString(R.string.str_pinout_opt_spi25),
                getString(R.string.str_pinout_opt_i2c24),
                getString(R.string.str_pinout_opt_mw93),
                getString(R.string.str_pinout_opt_parallel),
                getString(R.string.str_pinout_opt_icsp),
                getString(R.string.str_pinout_opt_pic_icsp),
                getString(R.string.str_pinout_opt_avrisp),
                getString(R.string.str_pinout_opt_plcc32)
        };

        new AlertDialog.Builder(this)
                .setCustomTitle(createCustomDialogTitle(getString(R.string.str_pinouts_de_hard)))
                .setItems(options, (dialog, which) -> {
                    ImageView iv = new ImageView(this);
                    iv.setBackgroundColor(0xFF12141D);
                    int pad = (int) (8 * getResources().getDisplayMetrics().density);
                    iv.setPadding(pad, pad, pad, pad);
                    String title = options[which];

                    switch (which) {
                        case 0:
                            PinoutView.dibujarZIF40(this, iv);
                            break;
                        case 1:
                            PinoutView.dibujarSPI25(this, iv);
                            break;
                        case 2:
                            PinoutView.dibujarI2C24(this, iv);
                            break;
                        case 3:
                            PinoutView.dibujarMicrowire93(this, iv);
                            break;
                        case 4:
                            PinoutView.dibujarParallelDIP(this, iv);
                            break;
                        case 5:
                            PinoutView.dibujarICSP(this, iv);
                            break;
                        case 6:
                            PinoutView.dibujarPIC_ICSP(this, iv);
                            break;
                        case 7:
                            PinoutView.dibujarAVRISP(this, iv);
                            break;
                        case 8:
                        default:
                            PinoutView.dibujarPLCC32(this, iv);
                            break;
                    }

                    ScrollView scroll = new ScrollView(this);
                    scroll.addView(iv);
                    new AlertDialog.Builder(this)
                            .setCustomTitle(createCustomDialogTitle(title))
                            .setView(scroll)
                            .setPositiveButton(R.string.str_cerrar, null)
                            .show();
                })
                .setNegativeButton(R.string.str_cancelar, null)
                .show();
    }

    // ────────── About & Licenses Dialog ──────────────────────────────────────

    private void showAboutDialog() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setBackgroundColor(0xFF12141D);
        TextView aboutText = new TextView(this);
        int padding = (int) (18 * getResources().getDisplayMetrics().density);
        aboutText.setPadding(padding, padding, padding, padding / 2);
        aboutText.setMovementMethod(LinkMovementMethod.getInstance());
        aboutText.setTextColor(0xFFECEFF1);
        aboutText.setLinkTextColor(0xFF00BFA5);
        aboutText.setTextSize(14f);

        String aboutHtml = getString(R.string.str_about_html);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            aboutText.setText(Html.fromHtml(aboutHtml, Html.FROM_HTML_MODE_COMPACT));
        } else {
            @SuppressWarnings("deprecation")
            CharSequence text = Html.fromHtml(aboutHtml);
            aboutText.setText(text);
        }

        scrollView.addView(aboutText);

        new AlertDialog.Builder(this)
                .setCustomTitle(createCustomDialogTitle(getString(R.string.str_acerca_de_titulo)))
                .setView(scrollView)
                .setPositiveButton(R.string.str_cerrar, null)
                .show();
    }

    private View createCustomDialogTitle(String titleText) {
        TextView tv = new TextView(this);
        tv.setText(titleText);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(0xFFECEFF1);
        int padH = (int) (20 * getResources().getDisplayMetrics().density);
        int padV = (int) (16 * getResources().getDisplayMetrics().density);
        tv.setPadding(padH, padV, padH, padV / 2);
        tv.setBackgroundColor(0xFF12141D);
        return tv;
    }

    // ────────── Helpers ──────────────────────────────────────────────────────

    private String getSelectedChip() {
        return etChipModel.getText() != null ? etChipModel.getText().toString().trim() : "";
    }

    private void saveSelectedChip(String chip) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_SELECTED_CHIP, chip).apply();
    }

    private String getSelectedDevice() {
        if (spinnerDevices != null && spinnerDevices.getSelectedItem() != null) {
            return spinnerDevices.getSelectedItem().toString();
        }
        return SUPPORTED_DEVICES[0];
    }

    private void saveSelectedDevice(String device) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_SELECTED_DEVICE, device).apply();
    }

    private void logRaw(String chunk) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            appendRawLogOnUi(chunk);
        } else {
            runOnUiThread(() -> appendRawLogOnUi(chunk));
        }
    }

    private void log(String msg) {
        logRaw(msg + "\n");
    }

    private void appendRawLogOnUi(String text) {
        synchronized (consoleLines) {
            if (consoleLines.isEmpty()) {
                consoleLines.add(new StringBuilder());
                currentLineIndex = 0;
            }

            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (c == '\n') {
                    consoleLines.add(new StringBuilder());
                    currentLineIndex = consoleLines.size() - 1;
                    cursorAtStartOfLine = false;
                } else if (c == '\r') {
                    cursorAtStartOfLine = true;
                } else if (c == '\b') {
                    StringBuilder currentLine = consoleLines.get(currentLineIndex);
                    if (currentLine.length() > 0) {
                        currentLine.setLength(currentLine.length() - 1);
                    }
                } else {
                    StringBuilder currentLine = consoleLines.get(currentLineIndex);
                    if (cursorAtStartOfLine) {
                        currentLine.setLength(0);
                        cursorAtStartOfLine = false;
                    }
                    currentLine.append(c);
                }
            }

            while (consoleLines.size() > 1200) {
                consoleLines.remove(0);
                currentLineIndex--;
            }
            if (currentLineIndex < 0) currentLineIndex = 0;
        }

        if (!isLogUpdatePending) {
            isLogUpdatePending = true;
            logHandler.postDelayed(logUpdater, 80);
        }
    }

    /**
     * Pregunta a minipro (-k) qué programador está conectado realmente.
     * Necesario porque TL866II+, T48 y T56 comparten el VID:PID a466:0a53.
     */
    private void probeProgrammerModel() {
        if (programmerInBootloader || usbController == null || usbController.getCurrentFd() < 0) {
            return;
        }
        log(getString(R.string.str_programmer_probe_start));
        executeMinipro("-k");
    }

    private void handleProgrammerProbeResult(int exitCode, String[] args) {
        boolean isProbe = false;
        for (String arg : args) {
            if ("-k".equals(arg) || "--presence_check".equals(arg)) {
                isProbe = true;
                break;
            }
        }
        if (!isProbe) {
            return;
        }

        StringBuilder sb = new StringBuilder();
        synchronized (currentOutputLines) {
            for (String line : currentOutputLines) {
                sb.append(line);
            }
        }

        String model = exitCode == 0 ? ProgrammerModel.fromMiniproProbe(sb.toString()) : null;
        runOnUiThread(() -> {
            if (model == null) {
                log(getString(R.string.str_programmer_probe_failed));
                return;
            }
            for (int i = 0; i < SUPPORTED_DEVICES.length; i++) {
                if (SUPPORTED_DEVICES[i].equalsIgnoreCase(model)) {
                    spinnerDevices.setSelection(i);
                    saveSelectedDevice(SUPPORTED_DEVICES[i]);
                    break;
                }
            }
            log(getString(R.string.str_programmer_detected, model));
        });
    }

    private String getMiniproProgrammerFlag() {
        String dev = getSelectedDevice();
        if (dev == null) return "TL866II";
        String d = dev.trim().toUpperCase();
        if (d.contains("II")) return "TL866II";
        if (d.contains("TL866A") || d.contains("TL866CS") || d.contains("CS") || d.contains("866A")) return "TL866A";
        if (d.contains("T48")) return "T48";
        if (d.contains("T56")) return "T56";
        if (d.contains("T76")) return "T76";
        return "TL866II";
    }

    /**
     * Traduce los errores más frecuentes de minipro a una sugerencia accionable.
     * El mensaje original se conserva en el terminal; esto solo añade contexto.
     */
    private void maybeLogMiniproHint() {
        StringBuilder sb = new StringBuilder();
        synchronized (currentOutputLines) {
            for (String line : currentOutputLines) {
                sb.append(line);
            }
        }
        String output = sb.toString().toLowerCase(java.util.Locale.US);
        if (output.contains("in bootloader mode")) {
            log(getString(R.string.str_hint_bootloader));
        } else if (output.contains("no programmer found")) {
            log(getString(R.string.str_hint_no_programmer));
        } else if (output.contains("device") && output.contains("not found")) {
            log(getString(R.string.str_hint_chip_not_found));
        } else if (output.contains("invalid chip id") || output.contains("chip id mismatch")) {
            log(getString(R.string.str_hint_chip_id));
        }
    }

    private void executeMinipro(String... args) {
        executeMinipro(getFilesDir(), args);
    }

    private void executeMinipro(File workDir, String... args) {
        if (programmerInBootloader) {
            log(getString(R.string.str_bootloader_blocked));
            return;
        }
        final File dir = (workDir != null && workDir.isDirectory()) ? workDir : getFilesDir();
        operationWorkingDir = dir;
        Runnable snapshot = null;
        String operation = detectVaultOperation(args);
        if (operation != null && isProActive()) {
            final String operationName = operation;
            final String chip = getSelectedChip();
            snapshot = () -> autoSnapshot(operationName, chip);
        }
        miniproNotificationText = describeMiniproOperation(args);
        if (shouldUseForegroundService(args)) {
            MiniproOperationService.start(this, miniproNotificationText);
        }
        if (ChipEmulation.isEnabled()) {
            if (!ChipEmulation.execute(this, args, dir, snapshot, miniproCallback)) {
                MiniproOperationService.stop(getApplicationContext());
                log(getString(R.string.str_operation_in_progress));
            }
            return;
        }
        miniproExecutor.executeCommand(args, usbController.getCurrentFd(), snapshot, dir);
    }

    private boolean shouldUseForegroundService(String[] args) {
        if (args == null) return false;
        for (String arg : args) {
            if ("-r".equals(arg) || "--read".equals(arg)
                    || "-w".equals(arg) || "--write".equals(arg)
                    || "-m".equals(arg) || "--verify".equals(arg)
                    || "-E".equals(arg) || "--erase".equals(arg)
                    || "-a".equals(arg) || "--auto_detect".equals(arg)
                    || "-b".equals(arg) || "--blank_check".equals(arg)
                    || "-D".equals(arg) || "--read_id".equals(arg)
                    || "-z".equals(arg) || "--pin_check".equals(arg)
                    || "-T".equals(arg) || "--logic_test".equals(arg)
                    || "-t".equals(arg) || "--hardware_check".equals(arg)
                    || "-F".equals(arg) || "--update".equals(arg)) {
                return true;
            }
        }
        return false;
    }

    private String describeMiniproOperation(String[] args) {
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if ("-r".equals(arg) || "--read".equals(arg)) {
                    return getString(R.string.minipro_notification_reading);
                }
                if ("-w".equals(arg) || "--write".equals(arg)) {
                    return getString(R.string.minipro_notification_writing);
                }
                if ("-m".equals(arg) || "--verify".equals(arg)) {
                    return getString(R.string.minipro_notification_verifying);
                }
                if ("-E".equals(arg) || "--erase".equals(arg)) {
                    return getString(R.string.minipro_notification_erasing);
                }
            }
        }
        return getString(R.string.minipro_notification_running);
    }


    private void applyDemoModeIfNeeded() {
        if (!ChipEmulation.isEnabled()) {
            return;
        }
        if (btnAutodetectChip != null) btnAutodetectChip.setEnabled(true);
        if (btnVerify != null) btnVerify.setEnabled(true);
        if (btnRead != null) btnRead.setEnabled(true);
        if (btnWrite != null) btnWrite.setEnabled(true);
        if (btnEraseChip != null) btnEraseChip.setEnabled(true);
        if (tvStatus != null) {
            tvStatus.setText(getString(R.string.str_status_usb_connected, getSelectedDevice()));
        }
        if (getSelectedChip().isEmpty()) {
            etChipModel.setText("24LC256");
            saveSelectedChip("24LC256");
        }
        File demoRom = new File(getFilesDir(), "rom.bin");
        if (!demoRom.exists() || demoRom.length() == 0) {
            try (FileOutputStream fos = new FileOutputStream(demoRom)) {
                byte[] data = new byte[32768];
                for (int i = 0; i < data.length; i++) {
                    data[i] = (byte) ((i * 31) & 0xFF);
                }
                fos.write(data);
            } catch (Exception e) {
                Log.w(TAG, "No se pudo crear rom.bin de demostración", e);
            }
        }
    }

    private void handleTerminalAppTool(String command) {
        if (command == null) return;
        switch (command) {
            case "vault":
                handleProFeature(this::showVaultDialog);
                break;
            case "integrity":
                handleProFeature(this::showCurrentIntegrity);
                break;
            case "report":
                handleProFeature(this::showTechnicalReport);
                break;
            case "hex":
                if (!isProActive()) {
                    InterstitialAdManager.preload(this);
                }
                startActivity(new Intent(this, HexViewerActivity.class));
                break;
            case "diff":
                startActivity(new Intent(this, HexDiffActivity.class));
                break;
            case "pro":
                showProDialog();
                break;
            default:
                break;
        }
    }

    // ────────── Terminal interactiva ────────────────────────────────────────

    private void setupTerminalControls() {
        terminalExecutor = new TerminalExecutor(this, new TerminalExecutor.Callback() {
            @Override
            public void onOutput(String text) {
                logRaw(text);
            }

            @Override
            public void onClearRequested() {
                clearTerminalOutput();
            }

            @Override
            public void onWorkingDirectoryChanged(File dir) {
                updateTerminalPrompt();
            }

            @Override
            public void onMiniproCommand(String[] tokens, File workingDir) {
                handleTerminalMiniproCommand(tokens, workingDir);
            }

            @Override
            public void onCommandFinished(int exitCode) {
            }

            @Override
            public void onShellCommandStarted() {
                if (btnAbort != null) btnAbort.setVisibility(View.VISIBLE);
            }

            @Override
            public void onShellCommandFinished() {
                if (btnAbort != null && (miniproExecutor == null || !miniproExecutor.isRunning())) {
                    btnAbort.setVisibility(View.GONE);
                }
            }

            @Override
            public void onAppToolCommand(String command) {
                handleTerminalAppTool(command);
            }
        });

        if (btnAbort != null) {
            btnAbort.setOnClickListener(v -> {
                MiniproOperationService.stop(getApplicationContext());
                ChipEmulation.abort();
                if (terminalExecutor != null) {
                    terminalExecutor.abortCurrentCommand();
                }
                if (!ChipEmulation.isEnabled()) {
                    miniproExecutor.abort();
                }
            });
        }
        if (btnSend != null) btnSend.setOnClickListener(v -> submitTerminalCommand());
        if (btnToggleControls != null) {
            btnToggleControls.setOnClickListener(v -> toggleControlsVisibility());
        }
        if (etCommand != null) {
            etCommand.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE
                        || (event != null && event.getAction() == KeyEvent.ACTION_DOWN
                        && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                    submitTerminalCommand();
                    return true;
                }
                return false;
            });
            etCommand.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                        navigateHistory(-1);
                        return true;
                    } else if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        navigateHistory(1);
                        return true;
                    }
                }
                return false;
            });
        }
        if (btnHistoryPrev != null) btnHistoryPrev.setOnClickListener(v -> navigateHistory(-1));
        if (btnHistoryNext != null) btnHistoryNext.setOnClickListener(v -> navigateHistory(1));
        if (btnArrowLeft != null) btnArrowLeft.setOnClickListener(v -> moveTerminalCursor(-1));
        if (btnArrowRight != null) btnArrowRight.setOnClickListener(v -> moveTerminalCursor(1));
        if (btnTab != null) btnTab.setOnClickListener(v -> performTerminalTab());
        if (btnDelete != null) btnDelete.setOnClickListener(v -> backspaceTerminal());
        if (btnPaste != null) btnPaste.setOnClickListener(v -> pasteToTerminal());
        if (btnCopyLog != null) btnCopyLog.setOnClickListener(v -> copyLogToClipboard());
        if (btnTerminalClear != null) btnTerminalClear.setOnClickListener(v -> clearTerminalOutput());
        updateControlsToggleIcon();
        updateTerminalPrompt();
    }

    private void updateControlsToggleIcon() {
        if (btnToggleControls == null || layoutControls == null) return;
        boolean visible = layoutControls.getVisibility() == View.VISIBLE;
        btnToggleControls.setImageResource(visible
                ? R.drawable.ic_controls_collapse : R.drawable.ic_controls_expand);
        btnToggleControls.setContentDescription(getString(visible
                ? R.string.terminal_controls_hide : R.string.terminal_controls_show));
    }

    private void updateTerminalPrompt() {
        if (tvPrompt == null) return;
        String path = terminalExecutor != null
                ? terminalExecutor.getDisplayPath(terminalExecutor.getCurrentDir()) : "~";
        tvPrompt.setText(path + " " + getString(R.string.terminal_prompt));
    }

    private void toggleControlsVisibility() {
        if (layoutControls == null) return;
        boolean show = layoutControls.getVisibility() != View.VISIBLE;
        layoutControls.setVisibility(show ? View.VISIBLE : View.GONE);
        if (scrollControls != null) {
            scrollControls.setVisibility(show ? View.VISIBLE : View.GONE);
        }
        updateControlsToggleIcon();
        if (show) {
            if (lastImeBottom > 0) {
                View root = findViewById(R.id.main);
                if (root != null) {
                    root.post(() -> adjustControlsForIme(lastImeBottom, root));
                }
            }
            if (etCommand != null) {
                etCommand.clearFocus();
                InputMethodManager imm =
                        (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(etCommand.getWindowToken(), 0);
                }
            }
        }
    }

    private void submitTerminalCommand() {
        if (etCommand == null || terminalExecutor == null) return;
        String cmd = etCommand.getText() == null ? "" : etCommand.getText().toString().trim();
        if (cmd.isEmpty()) {
            return;
        }
        etCommand.setText("");
        historyIndex = -1;
        historyDraft = "";
        String prompt = tvPrompt != null && tvPrompt.getText() != null
                ? tvPrompt.getText().toString() : getString(R.string.terminal_prompt);
        log(prompt + " " + cmd);
        terminalExecutor.execute(cmd);
    }

    private void navigateHistory(int direction) {
        if (etCommand == null || terminalExecutor == null) return;
        List<String> history = terminalExecutor.getHistory();
        if (history.isEmpty()) {
            return;
        }
        if (historyIndex == -1) {
            historyIndex = history.size();
            historyDraft = etCommand.getText() == null ? "" : etCommand.getText().toString();
        }
        int newIndex = historyIndex + direction;
        if (newIndex < 0) {
            newIndex = 0;
        }
        if (newIndex >= history.size()) {
            historyIndex = -1;
            etCommand.setText(historyDraft);
            etCommand.setSelection(etCommand.getText() == null
                    ? 0 : etCommand.getText().length());
            return;
        }
        historyIndex = newIndex;
        String command = history.get(historyIndex);
        etCommand.setText(command);
        etCommand.setSelection(command.length());
    }

    private void moveTerminalCursor(int delta) {
        if (etCommand == null) return;
        int start = Math.max(0, etCommand.getSelectionStart());
        int end = Math.max(0, etCommand.getSelectionEnd());
        int newPos;
        if (start != end) {
            newPos = delta < 0 ? Math.min(start, end) : Math.max(start, end);
        } else {
            newPos = Math.max(0, Math.min(start + delta, etCommand.length()));
        }
        etCommand.setSelection(newPos);
    }

    private void performTerminalTab() {
        if (etCommand == null) return;
        int start = Math.max(0, etCommand.getSelectionStart());
        int end = Math.max(0, etCommand.getSelectionEnd());
        if (start > end) {
            int tmp = start;
            start = end;
            end = tmp;
        }
        etCommand.getText().replace(start, end, "    ");
    }

    private void backspaceTerminal() {
        if (etCommand == null) return;
        int start = Math.max(0, etCommand.getSelectionStart());
        int end = Math.max(0, etCommand.getSelectionEnd());
        if (start > end) {
            int tmp = start;
            start = end;
            end = tmp;
        }
        if (start != end) {
            etCommand.getText().delete(start, end);
        } else if (start > 0) {
            etCommand.getText().delete(start - 1, start);
        }
    }

    private void pasteToTerminal() {
        if (etCommand == null) return;
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip() || clipboard.getPrimaryClip() == null
                || clipboard.getPrimaryClip().getItemCount() == 0) {
            return;
        }
        CharSequence clip = clipboard.getPrimaryClip().getItemAt(0).getText();
        if (clip == null) return;
        int start = Math.max(0, etCommand.getSelectionStart());
        int end = Math.max(0, etCommand.getSelectionEnd());
        if (start > end) {
            int tmp = start;
            start = end;
            end = tmp;
        }
        etCommand.getText().replace(start, end, clip.toString());
    }

    private void copyLogToClipboard() {
        String logs = tvLog == null || tvLog.getText() == null ? "" : tvLog.getText().toString();
        if (logs.trim().isEmpty()) {
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(ClipData.newPlainText("terminal_logs", logs));
        Toast.makeText(this, R.string.str_copiado, Toast.LENGTH_SHORT).show();
    }

    private void clearTerminalOutput() {
        logHandler.removeCallbacks(logUpdater);
        isLogUpdatePending = false;
        synchronized (consoleLines) {
            consoleLines.clear();
            currentLineIndex = -1;
            cursorAtStartOfLine = false;
        }
        if (tvLog != null) {
            tvLog.setText("");
        }
    }

    private String[] injectProgrammerForQuery(List<String> args) {
        boolean hasListFlag = false;
        boolean hasProgrammerFlag = false;
        for (String a : args) {
            if ("-l".equals(a) || "-L".equals(a) || "--list".equals(a) || "--search".equals(a)
                    || "-d".equals(a) || "--get_info".equals(a)) {
                hasListFlag = true;
            }
            if ("-q".equals(a) || "--programmer".equals(a)) {
                hasProgrammerFlag = true;
            }
        }
        if (hasListFlag && !hasProgrammerFlag
                && (usbController == null || usbController.getCurrentFd() < 0)) {
            args.add(0, "-q");
            args.add(1, getMiniproProgrammerFlag());
        }
        return args.toArray(new String[0]);
    }

    private void handleTerminalMiniproCommand(String[] tokens, File workingDir) {
        if (tokens == null || tokens.length == 0) {
            return;
        }
        String cmd = tokens[0].toLowerCase(Locale.US);
        File workDir = (workingDir != null && workingDir.isDirectory())
                ? workingDir : getFilesDir();

        if ("minipro".equals(cmd) || "./minipro".equals(cmd) || "minipro_bin".equals(cmd)) {
            String[] args = tokens.length > 1
                    ? Arrays.copyOfRange(tokens, 1, tokens.length) : new String[0];
            if (args.length == 0) {
                log(getString(R.string.str_log_write_command_help));
                return;
            }
            executeMinipro(workDir, injectProgrammerForQuery(new ArrayList<>(Arrays.asList(args))));
            return;
        }

        if ("chip".equals(cmd)) {
            if (tokens.length < 2) {
                String chip = getSelectedChip();
                log(getString(R.string.terminal_chip_current,
                        chip.isEmpty() ? getString(R.string.terminal_chip_auto) : chip));
            } else {
                final String chip = tokens[1].trim();
                etChipModel.setText(chip);
                ChipDatabase.addRecentChip(this, chip);
                saveSelectedChip(chip);
                log(getString(R.string.str_chip_configured, chip));
            }
            return;
        }

        if ("programmer".equals(cmd)) {
            if (tokens.length < 2) {
                log(getString(R.string.terminal_programmer_current, getSelectedDevice()));
            } else {
                String requested = tokens[1].trim();
                int selectedIndex = -1;
                for (int i = 0; i < SUPPORTED_DEVICES.length; i++) {
                    if (SUPPORTED_DEVICES[i].equalsIgnoreCase(requested)) {
                        selectedIndex = i;
                        break;
                    }
                }
                if (selectedIndex < 0) {
                    for (int i = 0; i < SUPPORTED_DEVICES.length; i++) {
                        if (SUPPORTED_DEVICES[i].toUpperCase(Locale.US)
                                .contains(requested.toUpperCase(Locale.US))) {
                            selectedIndex = i;
                            break;
                        }
                    }
                }
                if (selectedIndex >= 0) {
                    spinnerDevices.setSelection(selectedIndex);
                    saveSelectedDevice(SUPPORTED_DEVICES[selectedIndex]);
                    log(getString(R.string.str_programmer_configured,
                            SUPPORTED_DEVICES[selectedIndex]));
                } else {
                    log(getString(R.string.str_programmer_configured, requested));
                }
            }
            return;
        }

        if ("probe".equals(cmd)) {
            executeMinipro(workDir, "-a", "8");
            return;
        }

        if ("erase".equals(cmd)) {
            String chip = getSelectedChip();
            if (chip.isEmpty()) {
                log(getString(R.string.str_terminal_no_chip));
                return;
            }
            executeMinipro(workDir, "-p", chip, "-E");
            return;
        }

        if ("read".equals(cmd) || "write".equals(cmd) || "verify".equals(cmd)) {
            if (tokens.length < 2) {
                log(getString(R.string.str_terminal_usage_file, cmd));
                return;
            }
            String chip = getSelectedChip();
            if (chip.isEmpty()) {
                log(getString(R.string.str_terminal_no_chip));
                return;
            }
            String file = tokens[1];
            File resolved = resolveAgainstDir(workDir, file);
            if (resolved == null || resolved.equals(getFilesDir())) {
                log(getString(R.string.str_terminal_invalid_filename));
                return;
            }
            if (!"read".equals(cmd) && (!resolved.exists() || !resolved.isFile())) {
                log(getString(R.string.str_terminal_file_missing, file));
                return;
            }
            String op = "read".equals(cmd) ? "-r" : ("write".equals(cmd) ? "-w" : "-m");
            executeMinipro(workDir, "-p", chip, op, resolved.getAbsolutePath());
            return;
        }
    }

    private File resolveAgainstDir(File baseDir, String path) {
        if (path == null || path.trim().isEmpty()) {
            return null;
        }
        String p = path.trim();
        File filesDir = getFilesDir();
        File f;
        if (p.equals("~")) {
            f = new File(filesDir.getAbsolutePath());
        } else if (p.startsWith("~/")) {
            f = new File(filesDir, p.substring(2));
        } else if (p.equals("/")) {
            f = new File(filesDir.getAbsolutePath());
        } else if (p.equals(filesDir.getAbsolutePath())
                || p.startsWith(filesDir.getAbsolutePath() + File.separator)) {
            f = new File(p);
        } else if (p.startsWith("/")) {
            f = new File(filesDir, p.substring(1));
        } else {
            f = new File(baseDir != null ? baseDir : filesDir, p);
        }
        try {
            String root = filesDir.getCanonicalPath();
            String target = f.getCanonicalPath();
            if (!target.equals(root) && !target.startsWith(root + File.separator)) {
                return null;
            }
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    private String toWorkspaceRelative(File file) {
        if (file == null) return null;
        try {
            String root = getFilesDir().getCanonicalPath();
            String target = file.getCanonicalPath();
            if (target.equals(root)) {
                return "";
            }
            if (target.startsWith(root + File.separator)) {
                return target.substring(root.length() + 1).replace(File.separatorChar, '/');
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private void clearTransientRomState(boolean notify) {
        hasReadData = false;
        lastReadFile = "rom.bin";
        File dumpFile = new File(getFilesDir(), "rom.bin");
        boolean exists = dumpFile.exists();
        boolean deleted = false;
        if (exists) {
            deleted = dumpFile.delete();
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .remove("bios_source")
                .remove(KEY_LAST_READ_FILE)
                .apply();
        if (notify) {
            if (exists) {
                if (deleted) {
                    log(getString(R.string.str_rom_deleted));
                } else {
                    log(getString(R.string.str_rom_delete_error));
                }
            } else {
                log(getString(R.string.str_no_file_deleted));
            }
        }
    }

    private int getVersionCode() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return (int) getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
            } else {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            }
        } catch (Exception e) {
            return 1;
        }
    }

    private void logRuntimeInfo() {
        log("Architecture: " + Build.SUPPORTED_ABIS[0] + " | SDK: " + Build.VERSION.SDK_INT);
        log("Device: " + Build.MANUFACTURER + " " + Build.MODEL);

        File nativeLibDir = new File(getApplicationInfo().nativeLibraryDir);
        File miniproBin = new File(nativeLibDir, "libminipro_bin.so");
        log("minipro binary: " + (miniproBin.exists() ? "OK - " + miniproBin.length() / 1024 + " KB" : "NOT FOUND"));

        File libusb = new File(nativeLibDir, "libusb_1_0.so");
        log("patched libusb: " + (libusb.exists() ? "OK - " + libusb.length() / 1024 + " KB" : "NOT FOUND"));

        log("Native JNI Bridge: " + stringFromJNI());
    }

    private void importFile(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new IllegalStateException(getString(R.string.str_err_open_file));
            }

            String fileName = getString(R.string.str_file_default_name);
            long fileSize = -1;
            try {
                android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null);
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) fileName = cursor.getString(idx);
                    int sizeIdx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE);
                    if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx);
                    cursor.close();
                }
            } catch (Exception ignored) {}

            if (fileSize > 128L * 1024 * 1024) {
                log(getString(R.string.str_file_too_large, (int) (fileSize / 1024 / 1024)));
                return;
            }

            boolean isIntelHex = fileName.toLowerCase().endsWith(".hex");
            File outFile = new File(getFilesDir(), "rom.bin");
            clearTransientRomState(false);
            long totalWritten = 0;

            try (OutputStream out = new FileOutputStream(outFile)) {
                if (isIntelHex) {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        baos.write(buffer, 0, read);
                    }
                    byte[] data = baos.toByteArray();
                    out.write(data);
                    totalWritten = data.length;
                } else {
                    byte[] buffer = new byte[65536];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        totalWritten += read;
                    }
                }
            }

            if (totalWritten == 0) {
                log(getString(R.string.str_file_empty));
                return;
            }

            String sizeStr;
            if (totalWritten >= 1024 * 1024) {
                sizeStr = String.format(Locale.US, "%.2f MB", totalWritten / (1024.0 * 1024.0));
            } else {
                sizeStr = String.format(Locale.US, "%.1f KB", totalWritten / 1024.0);
            }

            log(getString(R.string.str_rom_imported, fileName, sizeStr));
            hasReadData = false;

            SharedPreferences.Editor editor = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
            editor.putString("bios_source", getString(R.string.str_imported_label, fileName, sizeStr));
            editor.apply();
        } catch (Exception e) {
            log(getString(R.string.str_error) + ": " + e.getMessage());
        }
    }

    private void exportFileToUri(Uri uri) {
        File sourceFile = new File(getFilesDir(), lastReadFile);
        if (!sourceFile.exists()) {
            log(getString(R.string.str_error) + ": " + getString(R.string.str_err_no_data_visualize));
            return;
        }
        try (java.io.FileInputStream fis = new java.io.FileInputStream(sourceFile);
             java.nio.channels.FileChannel inChannel = fis.getChannel();
             OutputStream out = getContentResolver().openOutputStream(uri)) {

            if (out == null) throw new Exception(getString(R.string.str_err_open_file));

            if (out instanceof java.io.FileOutputStream) {
                java.nio.channels.FileChannel outChannel = ((java.io.FileOutputStream) out).getChannel();
                long size = inChannel.size();
                long transferred = 0;
                while (transferred < size) {
                    long n = inChannel.transferTo(transferred, size - transferred, outChannel);
                    if (n <= 0) break;
                    transferred += n;
                }
            } else {
                byte[] buffer = new byte[32768];
                int read;
                while ((read = fis.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            }
            log(getString(R.string.str_export_success, lastReadFile));
        } catch (Exception e) {
            log(getString(R.string.str_error) + ": " + e.getMessage());
        }
    }

    private void setupLogCopySupport() {
        tvLog.setOnLongClickListener(v -> {
            CharSequence text = tvLog.getText();
            if (text != null && text.length() > 0) {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = ClipData.newPlainText("Terminal Log", text);
                clipboard.setPrimaryClip(clip);
                Toast.makeText(this, R.string.str_copiado, Toast.LENGTH_SHORT).show();
            }
            return true;
        });
    }

    private void deleteRecursively(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        file.delete();
    }

    // =========================================================================
    // PUBLICIDAD GOOGLE ADMOB (BANNER)
    // =========================================================================

    private void initAds() {
        ConsentManager.requestConsent(this, canRequestAds -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            invalidateOptionsMenu();
            applyConsentState(canRequestAds);
        });
    }

    /** Inicializa o retira los anuncios según la decisión de privacidad. */
    private void applyConsentState(boolean canRequestAds) {
        if (canRequestAds && !isProActive()) {
            MobileAds.initialize(this, initializationStatus -> runOnUiThread(() -> {
                loadBannerAd();
                loadNativeAd();
            }));
        } else {
            destroyBanner();
            destroyNativeAd();
        }
    }

    /** Reaplica el estado tras cambiar las opciones de privacidad. */
    public void onConsentChanged() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        invalidateOptionsMenu();
        applyConsentState(ConsentManager.canRequestAds());
    }

    private void destroyBanner() {
        adsHandler.removeCallbacksAndMessages(null);
        bannerRetryCount = 0;
        if (adViewBanner != null) {
            adViewBanner.destroy();
            adViewBanner = null;
        }
        if (bannerContainer != null) {
            bannerContainer.removeAllViews();
            bannerContainer.setVisibility(View.GONE);
        }
    }

    private void loadBannerAd() {
        if (bannerContainer == null) return;
        if (!ConsentManager.canRequestAds() || isProActive()) {
            destroyBanner();
            return;
        }
        if (adViewBanner != null) return;
        try {
            adViewBanner = new AdView(this);
            adViewBanner.setAdUnitId("ca-app-pub-5141499161332805/6470549278");
            adViewBanner.setAdSize(getAdaptiveBannerAdSize());

            adViewBanner.setAdListener(new AdListener() {
                @Override
                public void onAdLoaded() {
                    super.onAdLoaded();
                    bannerRetryCount = 0;
                    Log.d("MainActivity", "Banner AdMob cargado exitosamente.");
                    if (bannerContainer != null) {
                        bannerContainer.setVisibility(View.VISIBLE);
                    }
                }

                @Override
                public void onAdFailedToLoad(@NonNull LoadAdError adError) {
                    super.onAdFailedToLoad(adError);
                    Log.e("MainActivity", "Banner AdMob fallo al cargar: Código=" + adError.getCode()
                            + ", Mensaje=" + adError.getMessage());
                    // Resetear para permitir una nueva carga desde loadBannerAd()
                    if (adViewBanner != null) {
                        adViewBanner.destroy();
                        adViewBanner = null;
                    }
                    if (bannerContainer != null) {
                        bannerContainer.removeAllViews();
                        bannerContainer.setVisibility(View.GONE);
                    }
                    // Un "No fill" no se reintenta: no hay inventario y volver a
                    // pedirlo cada 30 s solo degrada la entrega. Para fallos
                    // transitorios (red, error interno) se permite un único
                    // reintento a los 5 s.
                    if (adError.getCode() == AdRequest.ERROR_CODE_NO_FILL
                            || bannerRetryCount >= MAX_BANNER_RETRIES) {
                        return;
                    }
                    bannerRetryCount++;
                    adsHandler.postDelayed(() -> {
                        if (isFinishing() || isDestroyed() || isProActive()
                                || !ConsentManager.canRequestAds()) {
                            return;
                        }
                        loadBannerAd();
                    }, BANNER_RETRY_DELAY_MS);
                }
            });

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
            );
            bannerContainer.addView(adViewBanner, lp);

            AdRequest bannerRequest = new AdRequest.Builder().build();
            adViewBanner.loadAd(bannerRequest);
        } catch (Exception e) {
            Log.e("MainActivity", "Error inicializando banner: " + e.getMessage(), e);
        }
    }

    private void destroyNativeAd() {
        nativeAdLoading = false;
        if (currentNativeAd != null) {
            currentNativeAd.destroy();
            currentNativeAd = null;
        }
        if (nativeAdCard != null) {
            nativeAdCard.setVisibility(View.GONE);
        }
    }

    private void loadNativeAd() {
        if (nativeAdView == null || nativeAdCard == null) return;
        if (!ConsentManager.canRequestAds() || isProActive()) {
            destroyNativeAd();
            return;
        }
        // Evita peticiones duplicadas: applyProState() se ejecuta en cada
        // reanudación y antes se pedía un nativo nuevo aunque ya hubiera uno
        // cargado o una petición en curso.
        if (nativeAdLoading || currentNativeAd != null) return;
        nativeAdLoading = true;

        AdLoader adLoader = new AdLoader.Builder(this, "ca-app-pub-5141499161332805/8967205705")
                .forNativeAd(nativeAd -> {
                    nativeAdLoading = false;
                    if (isDestroyed() || isFinishing()) {
                        nativeAd.destroy();
                        return;
                    }
                    if (isProActive()) {
                        nativeAd.destroy();
                        destroyNativeAd();
                        return;
                    }
                    if (currentNativeAd != null) {
                        currentNativeAd.destroy();
                    }
                    currentNativeAd = nativeAd;
                    populateNativeAdView(nativeAd, nativeAdView);
                    nativeAdCard.setVisibility(View.VISIBLE);
                })
                .withAdListener(new AdListener() {
                    @Override
                    public void onAdFailedToLoad(@NonNull LoadAdError adError) {
                        nativeAdLoading = false;
                        Log.e("MainActivity", "AdMob Nativo fallo al cargar: Código=" + adError.getCode()
                                + ", Mensaje=" + adError.getMessage());
                        nativeAdCard.setVisibility(View.GONE);
                    }
                })
                .withNativeAdOptions(new NativeAdOptions.Builder().build())
                .build();

        adLoader.loadAd(new AdRequest.Builder().build());
    }

    private void populateNativeAdView(NativeAd nativeAd, NativeAdView adView) {
        TextView headlineView = adView.findViewById(R.id.ad_headline);
        TextView bodyView = adView.findViewById(R.id.ad_body);
        Button ctaView = adView.findViewById(R.id.ad_call_to_action);
        ImageView iconView = adView.findViewById(R.id.ad_app_icon);
        TextView advertiserView = adView.findViewById(R.id.ad_advertiser);

        adView.setHeadlineView(headlineView);
        adView.setBodyView(bodyView);
        adView.setCallToActionView(ctaView);
        adView.setIconView(iconView);
        adView.setAdvertiserView(advertiserView);

        if (headlineView != null) {
            headlineView.setText(nativeAd.getHeadline());
        }

        if (bodyView != null) {
            if (nativeAd.getBody() == null) {
                bodyView.setVisibility(View.GONE);
            } else {
                bodyView.setVisibility(View.VISIBLE);
                bodyView.setText(nativeAd.getBody());
            }
        }

        if (ctaView != null) {
            if (nativeAd.getCallToAction() == null) {
                ctaView.setVisibility(View.INVISIBLE);
            } else {
                ctaView.setVisibility(View.VISIBLE);
                ctaView.setText(nativeAd.getCallToAction());
            }
        }

        if (iconView != null) {
            if (nativeAd.getIcon() == null || nativeAd.getIcon().getDrawable() == null) {
                iconView.setVisibility(View.GONE);
            } else {
                iconView.setImageDrawable(nativeAd.getIcon().getDrawable());
                iconView.setVisibility(View.VISIBLE);
            }
        }

        if (advertiserView != null) {
            if (nativeAd.getAdvertiser() == null) {
                advertiserView.setVisibility(View.GONE);
            } else {
                advertiserView.setText(nativeAd.getAdvertiser());
                advertiserView.setVisibility(View.VISIBLE);
            }
        }

        adView.setNativeAd(nativeAd);
    }

    /**
     * Tamaño adaptativo anclado al ancho real de la pantalla.
     *
     * <p>Antes se usaba {@link AdSize#BANNER} (320x50 fijo) y el contenedor
     * quedaba centrado con franjas laterales. Con el tamaño adaptativo el
     * bloque ocupa todo el ancho disponible, como en PIC k150.</p>
     */
    private AdSize getAdaptiveBannerAdSize() {
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int widthPixels = dm.widthPixels;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                widthPixels = getWindowManager().getCurrentWindowMetrics().getBounds().width();
            }
            int widthDp = (int) (widthPixels / dm.density);
            return AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(this, widthDp);
        } catch (RuntimeException e) {
            Log.w("MainActivity", "Banner adaptativo no disponible: " + e.getMessage());
            return AdSize.BANNER;
        }
    }

    /**
     * Oculta el banner mientras un diálogo a pantalla completa (flujo Pro o
     * canje de pase) lo tapa por completo.
     */
    public void hideBannerForOverlay() {
        if (bannerContainer != null) {
            bannerContainer.setVisibility(View.GONE);
        }
    }

    /** Restaura el banner cuando el overlay a pantalla completa se cierra. */
    public void restoreBannerAfterOverlay() {
        if (bannerContainer == null || isFinishing() || isDestroyed()) {
            return;
        }
        if (!ConsentManager.canRequestAds() || isProActive() || adViewBanner == null) {
            bannerContainer.setVisibility(View.GONE);
            return;
        }
        bannerContainer.setVisibility(View.VISIBLE);
    }

    /**
     * Aplica los insets de ventana manteniendo la barra superior pegada al borde
     * físico de la pantalla (igual que PIC k150).
     *
     * Importante: NO se usa displayCutout para el borde superior. En este
     * dispositivo el recorte de cámara mide 72 px y aunque las barras del
     * sistema estén ocultas (modo inmersivo) ese inset seguía aplicándose,
     * dejando una franja azul vacía encima del título. El recorte solo se
     * respeta en los laterales (modo horizontal).
     */
    private void aplicarWindowInsets(View vistaPrincipal) {
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(vistaPrincipal, (v, windowInsets) -> {
            androidx.core.graphics.Insets barras;
            androidx.core.graphics.Insets recorte;
            androidx.core.graphics.Insets ime;
            try {
                barras = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
                recorte = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout());
                ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            } catch (Throwable t) {
                barras = androidx.core.graphics.Insets.NONE;
                recorte = androidx.core.graphics.Insets.NONE;
                ime = androidx.core.graphics.Insets.NONE;
            }
            v.setPadding(
                    Math.max(barras.left, recorte.left),
                    barras.top,
                    Math.max(barras.right, recorte.right),
                    Math.max(Math.max(barras.bottom, recorte.bottom), ime.bottom));
            final int imeBottom = ime.bottom;
            lastImeBottom = imeBottom;
            v.post(() -> adjustControlsForIme(imeBottom, v));
            return windowInsets;
        });
    }

    /**
     * Cuando el teclado (IME) está visible reduce la altura máxima del panel
     * de controles para reservar espacio a la barra de entrada y al historial
     * de la terminal. El panel sigue visible (no se oculta automáticamente) y
     * puede desplazarse; al cerrar el teclado recupera su altura normal.
     */
    private void adjustControlsForIme(int imeBottom, View root) {
        if (scrollControls == null || root == null) return;
        ViewGroup.LayoutParams lp = scrollControls.getLayoutParams();
        if (lp == null) return;
        if (imeBottom <= 0) {
            if (lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                scrollControls.setLayoutParams(lp);
            }
            return;
        }
        if (scrollControls.getVisibility() != View.VISIBLE) return;
        int density = (int) getResources().getDisplayMetrics().density;
        int rootHeight = root.getHeight() > 0
                ? root.getHeight()
                : getResources().getDisplayMetrics().heightPixels;
        int appBarHeight = appBarLayout != null && appBarLayout.getHeight() > 0
                ? appBarLayout.getHeight() : 64 * density;
        int adHeight = bannerContainer != null && bannerContainer.getVisibility() == View.VISIBLE
                && bannerContainer.getHeight() > 0 ? bannerContainer.getHeight() : 0;
        int mainPad = layoutMainUI != null
                ? layoutMainUI.getPaddingTop() + layoutMainUI.getPaddingBottom() : 0;
        int toolbarHeight = terminalToolbar != null && terminalToolbar.getHeight() > 0
                ? terminalToolbar.getHeight() : 39 * density;
        int inputHeight = layoutCommandInput != null && layoutCommandInput.getHeight() > 0
                ? layoutCommandInput.getHeight() : 48 * density;
        int available = rootHeight - root.getPaddingTop() - root.getPaddingBottom()
                - appBarHeight - adHeight - mainPad;
        int minLog = 64 * density;
        int cap = available - toolbarHeight - inputHeight - minLog;
        if (cap < 56 * density) {
            minLog = 32 * density;
            cap = available - toolbarHeight - inputHeight - minLog;
        }
        cap = Math.max(40 * density, Math.min(cap, 220 * density));
        if (lp.height != cap) {
            lp.height = cap;
            scrollControls.setLayoutParams(lp);
        }
    }

    /** Oculta las barras del sistema en modo inmersivo, igual que PIC k150. */
    private void ocultarBarrasSistema() {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            try {
                controller.hide(WindowInsetsCompat.Type.systemBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.setAppearanceLightStatusBars(false);
                controller.setAppearanceLightNavigationBars(false);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            ocultarBarrasSistema();
        }
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        ocultarBarrasSistema();
        return super.onKeyUp(keyCode, event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ocultarBarrasSistema();
        if (adViewBanner != null) {
            adViewBanner.resume();
        }

        String tracked = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_LAST_READ_FILE, "rom.bin");
        if (tracked != null && !tracked.isEmpty()) {
            lastReadFile = tracked;
        }
        File current = new File(getFilesDir(), lastReadFile);
        hasReadData = current.exists() && current.length() > 0;

        applyProState();
    }

    @Override
    protected void onPause() {
        proHandler.removeCallbacks(proTicker);
        if (adViewBanner != null) {
            adViewBanner.pause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        optionsMenu = null;
        proHandler.removeCallbacksAndMessages(null);
        adsHandler.removeCallbacksAndMessages(null);
        if (billingManager != null) {
            billingManager.destroy();
        }
        if (adViewBanner != null) {
            adViewBanner.destroy();
        }
        if (bannerContainer != null) {
            bannerContainer.removeAllViews();
        }
        destroyNativeAd();
        ChipEmulation.abort();
        if (terminalExecutor != null) {
            terminalExecutor.destroy();
        }
        if (miniproExecutor == null || !miniproExecutor.isRunning()) {
            MiniproOperationService.stop(getApplicationContext());
        }
        super.onDestroy();
        if (usbController != null) {
            usbController.unregisterReceiver();
        }
        executor.shutdownNow();
    }

    // ────────── Native methods ───────────────────────────────────────────────

    public native String stringFromJNI();
    public native void setUsbFd(int fd);
    public native void clearUsbFd();
}