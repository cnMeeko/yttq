package com.skyweather.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import com.skyweather.BuildConfig;
import com.skyweather.R;
import com.skyweather.data.OtaClient;

import java.io.File;
import java.util.List;
import java.util.Locale;

/** 软件更新：查 GitHub Releases → 自动测速选通道 → 下载 APK → 拉起安装 */
public class UpdateActivity extends AppCompatActivity {

    private TextView tvCur, tvLatest, tvNotes, tvStatus, tvChannels, btnCheck, btnDownload;
    private ProgressBar progress;

    private OtaClient.Release release;
    private boolean busy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_update);

        tvCur = findViewById(R.id.tv_cur);
        tvLatest = findViewById(R.id.tv_latest);
        tvNotes = findViewById(R.id.tv_notes);
        tvStatus = findViewById(R.id.tv_status);
        tvChannels = findViewById(R.id.tv_channels);
        btnCheck = findViewById(R.id.btn_check);
        btnDownload = findViewById(R.id.btn_download);
        progress = findViewById(R.id.progress);

        tvCur.setText("当前版本：" + BuildConfig.VERSION_NAME);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        btnCheck.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                check();
            }
        });

        btnDownload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                download();
            }
        });
    }

    private void check() {
        if (busy) return;
        busy = true;
        btnCheck.setEnabled(false);
        tvStatus.setText("正在检查更新…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final OtaClient.Release r = OtaClient.latest(UpdateActivity.this);
                    release = r;
                    final boolean newer = OtaClient.compare(r.version, BuildConfig.VERSION_NAME) > 0;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            busy = false;
                            btnCheck.setEnabled(true);
                            tvLatest.setText("最新版本：" + r.version);
                            tvNotes.setText(r.notes == null ? "" : r.notes.trim());
                            if (newer) {
                                tvStatus.setText("发现新版本 " + r.version + "（"
                                        + String.format(Locale.US, "%.1f", r.size / 1024f / 1024f)
                                        + " MB），点「下载并安装」开始，下载前会自动测速选最快的通道。");
                                btnDownload.setVisibility(View.VISIBLE);
                            } else {
                                tvStatus.setText("已经是最新版本，无需更新。");
                                btnDownload.setVisibility(View.GONE);
                            }
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            busy = false;
                            btnCheck.setEnabled(true);
                            tvStatus.setText("检查失败：" + e.getMessage() + "\n可以检查手机网络后再试一次。");
                        }
                    });
                }
            }
        }).start();
    }

    private void download() {
        if (busy || release == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(this, "请先允许本应用安装未知来源应用", Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {
            }
            return;
        }
        busy = true;
        btnDownload.setEnabled(false);
        btnCheck.setEnabled(false);
        progress.setVisibility(View.VISIBLE);
        progress.setProgress(0);
        tvStatus.setText("正在测速，挑最快的下载通道…");

        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<OtaClient.Channel> list = OtaClient.channels();
                final OtaClient.Channel best = OtaClient.fastest(release.apkUrl, list);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        StringBuilder sb = new StringBuilder("通道测速：\n");
                        for (OtaClient.Channel c : list) {
                            sb.append(c.ok ? "· " : "· × ")
                                    .append(c.name)
                                    .append(c.ok ? String.format(Locale.US, "  %.0f KB/s", c.speed) : "  不可用")
                                    .append("\n");
                        }
                        sb.append("已选：").append(best.name);
                        tvChannels.setText(sb.toString());
                        tvStatus.setText("正在通过「" + best.name + "」下载…");
                    }
                });

                File dir = getExternalFilesDir("ota");
                if (dir == null) dir = getCacheDir();
                if (!dir.exists()) dir.mkdirs();
                final File apk = new File(dir, release.apkName == null ? "update.apk" : release.apkName);

                try {
                    OtaClient.download(best.prefix, release.apkUrl, apk, new OtaClient.Progress() {
                        @Override
                        public void onProgress(final long done, final long total) {
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    int pct = total > 0 ? (int) (done * 100 / total) : 0;
                                    progress.setProgress(pct);
                                    tvStatus.setText(String.format(Locale.US,
                                            "正在通过「%s」下载  %d%%  %.1f / %.1f MB",
                                            best.name, pct, done / 1048576f,
                                            total > 0 ? total / 1048576f : release.size / 1048576f));
                                }
                            });
                        }
                    });
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            busy = false;
                            btnDownload.setEnabled(true);
                            btnCheck.setEnabled(true);
                            progress.setProgress(100);
                            tvStatus.setText("下载完成，正在打开安装程序…");
                            install(apk);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            busy = false;
                            btnDownload.setEnabled(true);
                            btnCheck.setEnabled(true);
                            tvStatus.setText("下载失败：" + e.getMessage() + "\n再点一次会从断点继续。");
                        }
                    });
                }
            }
        }).start();
    }

    private void install(File apk) {
        try {
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "打开安装程序失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}