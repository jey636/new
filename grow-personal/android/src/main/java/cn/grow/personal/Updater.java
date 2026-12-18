package cn.grow.personal;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In-app self-updater powered by GitHub Releases.
 * - Only performs network I/O when the user explicitly triggers an update check/download.
 * - Supports private repositories via a local read-only GitHub Fine-grained Token.
 * - Manually follows redirects and strips Authorization headers when leaving github.com/api.github.com.
 */
public class Updater {
    static final String DEFAULT_REPO = "jey636/new";
    static final String RELEASE_TAG = "latest";
    static final String STABLE = "cn.grow.personal.focus.stable";
    static final String PREFS = "grow_updater";

    static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, 0);
    }

    static String getToken(Context c) {
        return prefs(c).getString("gh_token", "").trim();
    }

    static void setToken(Context c, String token) {
        prefs(c).edit().putString("gh_token", token == null ? "" : token.trim()).apply();
    }

    static String normalizeCookie(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.regionMatches(true, 0, "cookie:", 0, 7)) s = s.substring(7).trim();
        return s.replace("\r", "").replace("\n", "; ");
    }

    static String getCookie(Context c) {
        return prefs(c).getString("cookie_str", "").trim();
    }

    static String getCookieTime(Context c) {
        return prefs(c).getString("cookie_time", "");
    }

    static void setCookie(Context c, String raw) {
        String clean = normalizeCookie(raw);
        String ts = clean.isEmpty() ? "" : new java.text.SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new java.util.Date());
        prefs(c).edit().putString("cookie_str", clean).putString("cookie_time", ts).apply();
    }

    static int countCookiePairs(String ck) {
        if (ck == null || ck.trim().isEmpty()) return 0;
        int cnt = 0;
        for (String part : ck.split(";")) {
            if (part.trim().contains("=")) cnt++;
        }
        return Math.max(1, cnt);
    }

    static String maskTail(String s) {
        if (s == null || s.isEmpty()) return "";
        String t = s.trim();
        if (t.length() <= 6) return "****";
        return "****" + t.substring(t.length() - 4);
    }

    static String cookieSummary(Context c) {
        String ck = getCookie(c);
        String tk = getToken(c);
        if (!ck.isEmpty()) {
            String ts = getCookieTime(c);
            return "Cookie 已就绪（" + countCookiePairs(ck) + " 项 · " + maskTail(ck) + "）"
                + (ts.isEmpty() ? "" : (" · " + ts));
        }
        if (!tk.isEmpty()) {
            return "更新凭证已配置（" + maskTail(tk) + "）· 点此管理 Cookie";
        }
        return "未配置 Cookie / 凭证 · 支持从剪贴板一键粘贴更新";
    }

    static boolean pasteCredentialFromClipboard(Main m) {
        try {
            android.content.ClipboardManager cm = m.getSystemService(android.content.ClipboardManager.class);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) {
                m.note("剪贴板为空，请先复制 Cookie 或 Token");
                return false;
            }
            CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(m);
            String txt = cs == null ? "" : cs.toString().trim();
            if (txt.isEmpty()) {
                m.note("剪贴板中没有文本内容");
                return false;
            }
            if (txt.startsWith("github_pat_") || txt.startsWith("ghp_") || txt.startsWith("gho_")) {
                setToken(m, txt);
                m.note("已从剪贴板更新 GitHub 凭证（" + maskTail(txt) + "）");
            } else {
                setCookie(m, txt);
                String saved = getCookie(m);
                m.note("已更新 Cookie（共 " + countCookiePairs(saved) + " 项 · " + maskTail(saved) + "）");
            }
            return true;
        } catch (Throwable e) {
            m.note("读取剪贴板失败");
            return false;
        }
    }

    static String getRepo(Context c) {
        String r = prefs(c).getString("gh_repo", DEFAULT_REPO).trim();
        return r.isEmpty() ? DEFAULT_REPO : r;
    }

    static long currentVersionCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) return pi.getLongVersionCode();
            return pi.versionCode;
        } catch (Throwable ignored) {
            return 1L;
        }
    }

    static String currentVersionName(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (pi.versionName != null && !pi.versionName.isEmpty()) return pi.versionName;
        } catch (Throwable ignored) {}
        return "1.1";
    }

    static class ReleaseInfo {
        long versionCode;
        String versionName;
        String notes;
        String updatedAt;
        String apkApiUrl;
        String packageId;
        long apkSize;
        String htmlUrl;
    }

    static boolean isAllowedHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.US);
        return "api.github.com".equals(h)
            || "github.com".equals(h)
            || h.endsWith(".githubusercontent.com");
    }

    static boolean isGithubAuthHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.US);
        return "api.github.com".equals(h) || "github.com".equals(h);
    }

    /** Opens an HTTPS connection to GitHub and safely handles cross-host 302 redirects without leaking Bearer token. */
    static HttpURLConnection openSafeHttps(String urlStr, String accept, String token) throws IOException {
        String current = urlStr;
        for (int hop = 0; hop < 6; hop++) {
            URL u = new URL(current);
            if (!"https".equalsIgnoreCase(u.getProtocol()) || !isAllowedHost(u.getHost())) {
                throw new IOException("已拦截非 GitHub 安全域名：" + u.getHost());
            }
            HttpURLConnection conn = (HttpURLConnection) u.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "GrowPersonal-Android/" + RELEASE_TAG);
            if (accept != null && !accept.isEmpty()) conn.setRequestProperty("Accept", accept);
            if (isGithubAuthHost(u.getHost())) {
                conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
                if (token != null && !token.isEmpty()) {
                    conn.setRequestProperty("Authorization", "Bearer " + token);
                }
            }
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) throw new IOException("重定向地址为空");
                current = new URL(u, loc).toString();
                // After leaving GitHub API to CDN/S3, do not keep API octet-stream/json header conflicts
                if (!isGithubAuthHost(new URL(current).getHost())) accept = "*/*";
                continue;
            }
            return conn;
        }
        throw new IOException("重定向次数过多");
    }

    static String readAllUtf8(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        return bos.toString("UTF-8");
    }

    static ReleaseInfo fetchLatestRelease(String repo, String token) throws Exception {
        // Fast zero-rate-limit direct fetch for public Releases when no token is required
        if (token == null || token.isEmpty()) {
            String directMeta = "https://github.com/" + repo + "/releases/latest/download/version.json";
            HttpURLConnection dc = openSafeHttps(directMeta, "*/*", "");
            try {
                int dCode = dc.getResponseCode();
                if (dCode >= 200 && dCode < 300) {
                    JSONObject meta = new JSONObject(readAllUtf8(dc.getInputStream()));
                    ReleaseInfo info = new ReleaseInfo();
                    info.packageId = meta.optString("packageId", "");
                    info.versionCode = meta.optLong("versionCode", 0L);
                    info.versionName = meta.optString("versionName", "最新版");
                    info.notes = meta.optString("notes", "");
                    info.updatedAt = meta.optString("updatedAt", "");
                    info.apkApiUrl = "https://github.com/" + repo + "/releases/latest/download/" + ApkProvider.APK_NAME;
                    info.apkSize = meta.optLong("apkSize", 0L);
                    info.htmlUrl = "https://github.com/" + repo + "/releases/latest";
                    return info;
                }
            } catch (Throwable ignored) {
            } finally {
                dc.disconnect();
            }
        }

        String apiUrl = "https://api.github.com/repos/" + repo + "/releases/latest";
        HttpURLConnection conn = openSafeHttps(apiUrl, "application/vnd.github+json", token);
        try {
            int code = conn.getResponseCode();
            if (code == 401) throw new IOException("Token 无效或已过期，请重新填写只读 Token");
            if (code == 403) throw new IOException("权限不足或请求受限，请确认 Token 已勾选 Contents: Read-only");
            if (code == 404) {
                throw new IOException(token.isEmpty()
                    ? "未找到版本（私有仓库请先填写只读 Token）"
                    : "未找到最新发布包，请等待最新 Actions 构建完成");
            }
            if (code < 200 || code >= 300) throw new IOException("GitHub 返回状态码 " + code);

            JSONObject rel = new JSONObject(readAllUtf8(conn.getInputStream()));
            ReleaseInfo info = new ReleaseInfo();
            info.htmlUrl = rel.optString("html_url", "https://github.com/" + repo + "/releases/latest");
            info.notes = rel.optString("body", "");
            info.updatedAt = rel.optString("published_at", "");
            info.versionName = rel.optString("name", "最新版");

            JSONArray assets = rel.optJSONArray("assets");
            String metaApiUrl = null;
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.optJSONObject(i);
                    if (a == null) continue;
                    String name = a.optString("name");
                    if (ApkProvider.APK_NAME.equals(name)) {
                        info.apkApiUrl = a.optString("url");
                        info.apkSize = a.optLong("size", 0L);
                    } else if ("version.json".equals(name)) {
                        metaApiUrl = a.optString("url");
                    }
                }
            }
            if (info.apkApiUrl == null || info.apkApiUrl.isEmpty()) {
                throw new IOException("Release 中未找到可安装的 APK 文件");
            }
            if (metaApiUrl != null && !metaApiUrl.isEmpty()) {
                HttpURLConnection mc = openSafeHttps(metaApiUrl, "application/octet-stream", token);
                try {
                    if (mc.getResponseCode() >= 200 && mc.getResponseCode() < 300) {
                        JSONObject meta = new JSONObject(readAllUtf8(mc.getInputStream()));
                        info.packageId = meta.optString("packageId", "");
                        info.versionCode = meta.optLong("versionCode", 0L);
                        if (!meta.optString("versionName").isEmpty()) info.versionName = meta.optString("versionName");
                        if (!meta.optString("notes").isEmpty()) info.notes = meta.optString("notes");
                        if (!meta.optString("updatedAt").isEmpty()) info.updatedAt = meta.optString("updatedAt");
                    }
                } finally {
                    mc.disconnect();
                }
            }
            return info;
        } finally {
            conn.disconnect();
        }
    }

    private static Signature[] signers(PackageInfo info) {
        if (Build.VERSION.SDK_INT >= 28)
            return info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
        return info.signatures;
    }

    static void verifyUpgrade(Context context, File file, ReleaseInfo expected) throws IOException {
        if (expected.apkSize <= 0 || file.length() != expected.apkSize)
            throw new IOException("文件大小不符，请重新检查更新。");
        PackageManager pm = context.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo apk = pm.getPackageArchiveInfo(file.getAbsolutePath(), flags);
        if (apk == null) throw new IOException("安装包无法验证，请重新检查更新。");
        if (!STABLE.equals(context.getPackageName()) || !context.getPackageName().equals(apk.packageName))
            throw new IOException("安装包与当前应用不同。请先导出备份，保留原应用。");
        PackageInfo installed;
        try {
            installed = pm.getPackageInfo(context.getPackageName(), flags);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException("无法核对本机版本，已停止安装。", e);
        }
        long code = Build.VERSION.SDK_INT >= 28 ? apk.getLongVersionCode() : apk.versionCode;
        if (code != expected.versionCode || !expected.versionName.equals(apk.versionName) || code <= currentVersionCode(context))
            throw new IOException("安装包版本不符或未高于本机版本，请重新检查更新。");
        if (apk.applicationInfo == null ||
                (apk.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0)
            throw new IOException("不能安装调试版本。");
        Signature[] before = signers(installed), after = signers(apk);
        if (before == null || after == null || before.length != 1 || after.length != 1 || !before[0].equals(after[0]))
            throw new IOException("签名不同，无法覆盖安装。请保留当前应用并导出备份，等待兼容版本。");
    }

    static boolean launchInstall(Main m) {
        File apk = ApkProvider.apkFile(m);
        if (!apk.exists() || apk.length() < 4096) {
            m.note("安装包不存在，请先下载");
            return false;
        }
        if (Build.VERSION.SDK_INT >= 26 && !m.getPackageManager().canRequestPackageInstalls()) {
            m.note("请先开启「允许安装未知应用」，返回后再点安装");
            try {
                Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + m.getPackageName()));
                m.startActivity(perm);
            } catch (Throwable e) {
                m.note("请在系统设置中允许向内生长安装应用");
            }
            return false;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(ApkProvider.apkUri(m), ApkProvider.MIME_APK);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            m.startActivity(intent);
            return true;
        } catch (Throwable e) {
            m.note("拉起安装器失败：" + e.getMessage());
            return false;
        }
    }

    static String fmtMb(long bytes) {
        return String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f));
    }

    /** Borderless 26dp Liquid Glass In-App Updater Sheet */
    static void showUpdateSheet(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        final Handler ui = new Handler(Looper.getMainLooper());
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final ReleaseInfo[] found = new ReleaseInfo[1];
        final boolean[] downloaded = {false};

        long curCode = currentVersionCode(m);
        String curName = currentVersionName(m);
        String repo = getRepo(m);

        ScrollView sv = new ScrollView(m);
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(18));
        sv.addView(box);

        // Header + Version badge
        LinearLayout head = new LinearLayout(m);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(head, m.vParams(0, 12));

        TextView hTitle = m.text(head, "应用内更新", 18, m.INK, true);
        hTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView verBadge = m.text(head, "当前 v" + curName + " · #" + curCode, 11.5f, m.ACCENT, true);
        verBadge.setBackground(m.round(m.ACCENT_SOFT, 0, 11));
        verBadge.setPadding(m.dp(10), m.dp(4), m.dp(10), m.dp(4));

        // Status & Notes Frosted Sub-Card
        LinearLayout statusCard = new LinearLayout(m);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setBackground(m.round(m.RECESSED, 0, 16));
        statusCard.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
        box.addView(statusCard, m.vParams(0, 12));

        TextView tvStatus = m.text(statusCard, "正在检查公开源最新版本…", 13.5f, m.INK, true);
        TextView tvNotes = m.text(statusCard, "公开更新源：" + repo + " (" + RELEASE_TAG + " · 免 Token)", 12, m.MUTED, false);
        tvNotes.setPadding(0, m.dp(4), 0, 0);

        ProgressBar pb = new ProgressBar(m, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(0);
        pb.setVisibility(View.GONE);
        statusCard.addView(pb, m.vParams(10, 2));

        // Compact link to Cookie & Credential Sheet (clean zero-clutter public update UI)
        LinearLayout credLinkRow = new LinearLayout(m);
        credLinkRow.setOrientation(LinearLayout.HORIZONTAL);
        credLinkRow.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(credLinkRow, m.vParams(0, 10));
        TextView credHint = m.text(credLinkRow, "公开仓库免登录直连更新", 12, m.MUTED, false);
        credHint.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView btnOpenCred = m.text(credLinkRow, "Cookie / 凭证管理 ›", 12, m.ACCENT, true);
        btnOpenCred.setPadding(m.dp(8), m.dp(4), m.dp(2), m.dp(4));

        // Primary & Secondary Action Buttons
        Button primaryBtn = m.styledButton(box, "立即检查更新", m.ACCENT, m.ON_ACCENT, 0, 14, 16, 12, null);
        primaryBtn.setLayoutParams(m.vParams(2, 10));
        CraftViews.attachPressScale(primaryBtn);

        LinearLayout subActs = new LinearLayout(m);
        subActs.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(subActs);

        final AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        d.setOnDismissListener(dlg -> cancelled.set(true));
        btnOpenCred.setOnClickListener(v -> {
            d.dismiss();
            showCredentialSheet(m);
        });

        Button backup = m.styledButton(subActs, "导出备份", m.RECESSED, m.SUB, 0, 12, 12, 9, v -> {
            d.dismiss();
            m.startExportBackup();
        });
        LinearLayout.LayoutParams backupLp = new LinearLayout.LayoutParams(0, -2, 1);
        backupLp.setMarginEnd(m.dp(8));
        backup.setLayoutParams(backupLp);

        Button closeBtn = m.styledButton(subActs, "收起", m.RECESSED, m.SUB, 0, 12, 12, 9, v -> d.dismiss());
        closeBtn.setTextSize(12);
        closeBtn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!STABLE.equals(m.getPackageName())) {
            tvStatus.setText("这是独立体验版，不能用正式版覆盖");
            tvNotes.setText("1.5 预览版与旧版分开保存。请先保存手记草稿，再到「我的 → 数据导入」导出备份。旧版可能无法读取每日计划和长期目标，核对前请保留原应用。");
            credLinkRow.setVisibility(View.GONE);
            primaryBtn.setVisibility(View.GONE);
            m.trackDialog(d);
            d.show();
            return;
        }
        final boolean[] busy = {false};

        Runnable startCheck = () -> {
            if (busy[0]) return;
            final String tok = getToken(m);
            busy[0] = true;
            found[0] = null;
            downloaded[0] = false;
            primaryBtn.setEnabled(false);
            primaryBtn.setText("正在检查更新…");
            tvStatus.setText("正在连接 GitHub Releases…");
            tvStatus.setTextColor(m.INK);
            tvNotes.setText("读取最新版本信息中");
            pb.setVisibility(View.VISIBLE);
            pb.setIndeterminate(true);

            new Thread(() -> {
                try {
                    ReleaseInfo info = fetchLatestRelease(repo, tok);
                    if (info.versionCode <= 0 || info.apkSize <= 0 || info.versionName.isEmpty())
                        throw new IOException("发布信息不完整，请稍后再试。");
                    if (!STABLE.equals(info.packageId))
                        throw new IOException("此版本不适用于当前应用，已停止更新。");
                    ui.post(() -> {
                        if (cancelled.get() || m.isFinishing() || m.isDestroyed()) return;
                        busy[0] = false;
                        found[0] = info.versionCode > curCode ? info : null;
                        pb.setIndeterminate(false);
                        pb.setVisibility(View.GONE);
                        primaryBtn.setEnabled(true);
                        boolean hasNewer = info.versionCode > curCode;
                        String sizeTxt = info.apkSize > 0 ? (" · " + fmtMb(info.apkSize)) : "";
                        if (hasNewer) {
                            tvStatus.setText("发现新版本 v" + info.versionName + " (Build " + info.versionCode + ")" + sizeTxt);
                            tvStatus.setTextColor(m.ACCENT);
                            primaryBtn.setText("下载并安装 v" + info.versionName);
                        } else {
                            tvStatus.setText(info.versionCode == curCode ? "当前已是最新版本" : "本机版本高于发布版本，已阻止降级");
                            tvStatus.setTextColor(m.INK);
                            primaryBtn.setText("重新检查更新");
                        }
                        tvNotes.setText(info.notes == null || info.notes.isEmpty() ? "包含最新界面优化与体验改进" : info.notes);
                    });
                } catch (Throwable err) {
                    final String msg = err.getMessage() != null ? err.getMessage() : "网络连接失败";
                    ui.post(() -> {
                        if (cancelled.get() || m.isFinishing() || m.isDestroyed()) return;
                        busy[0] = false;
                        pb.setIndeterminate(false);
                        pb.setVisibility(View.GONE);
                        primaryBtn.setEnabled(true);
                        primaryBtn.setText("重新检查更新");
                        tvStatus.setText("检查失败：" + msg);
                        tvStatus.setTextColor(m.URGENT);
                    });
                }
            }).start();
        };

        Runnable startDownload = () -> {
            if (busy[0] || found[0] == null || found[0].versionCode <= curCode) return;
            final ReleaseInfo info = found[0];
            final String tok = getToken(m);
            busy[0] = true;
            primaryBtn.setEnabled(false);
            primaryBtn.setText("正在下载安装包…");
            tvStatus.setText("正在下载 v" + info.versionName + "…");
            tvStatus.setTextColor(m.ACCENT);
            pb.setVisibility(View.VISIBLE);
            pb.setIndeterminate(info.apkSize <= 0);
            pb.setProgress(0);

            new Thread(() -> {
                File target = ApkProvider.apkFile(m);
                File tmp = new File(target.getParentFile(), java.util.UUID.randomUUID() + ".apk");
                HttpURLConnection conn = null;
                try {
                    conn = openSafeHttps(info.apkApiUrl, "application/octet-stream", tok);
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) throw new IOException("下载失败，状态码 " + code);
                    long total = conn.getContentLengthLong();
                    if (total <= 0) total = info.apkSize;
                    long done = 0;
                    int lastPct = -1;
                    try (InputStream is = conn.getInputStream();
                         FileOutputStream fos = new FileOutputStream(tmp)) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = is.read(buf)) > 0) {
                            if (cancelled.get()) throw new IOException("已取消下载");
                            if (done + n > info.apkSize) throw new IOException("文件超过发布大小");
                            fos.write(buf, 0, n);
                            done += n;
                            if (total > 0) {
                                int pct = (int) Math.min(100, (done * 100L) / total);
                                if (pct != lastPct) {
                                    lastPct = pct;
                                    final long dBytes = done, tBytes = total;
                                    final int fPct = pct;
                                    ui.post(() -> {
                                        if (cancelled.get()) return;
                                        pb.setIndeterminate(false);
                                        pb.setProgress(fPct);
                                        tvStatus.setText("正在下载 " + fmtMb(dBytes) + " / " + fmtMb(tBytes) + " (" + fPct + "%)");
                                    });
                                }
                            }
                        }
                    }
                    verifyUpgrade(m, tmp, info);
                    if (cancelled.get()) throw new IOException("已取消下载");
                    if (!tmp.renameTo(target)) throw new IOException("无法写入本地安装缓存");

                    ui.post(() -> {
                        if (cancelled.get() || m.isFinishing() || m.isDestroyed()) return;
                        busy[0] = false;
                        downloaded[0] = true;
                        pb.setIndeterminate(false);
                        pb.setProgress(100);
                        primaryBtn.setEnabled(true);
                        primaryBtn.setText("立即安装 v" + info.versionName);
                        tvStatus.setText("下载完成，正在拉起系统安装器…");
                        if (!launchInstall(m)) {
                            tvStatus.setText("安装包已就绪，请授权「允许安装未知应用」后点击「立即安装」");
                        }
                    });
                } catch (Throwable err) {
                    if (tmp.exists()) tmp.delete();
                    final String msg = err.getMessage() != null ? err.getMessage() : "下载中断";
                    ui.post(() -> {
                        if (cancelled.get() || m.isFinishing() || m.isDestroyed()) return;
                        busy[0] = false;
                        pb.setIndeterminate(false);
                        pb.setVisibility(View.GONE);
                        primaryBtn.setEnabled(true);
                        found[0] = null;
                        primaryBtn.setText("重新检查更新");
                        tvStatus.setText("未安装 · " + msg);
                        tvStatus.setTextColor(m.URGENT);
                    });
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }).start();
        };

        primaryBtn.setOnClickListener(v -> {
            if (downloaded[0]) {
                launchInstall(m);
            } else if (found[0] != null) {
                startDownload.run();
            } else {
                startCheck.run();
            }
        });

        m.trackDialog(d);
        d.show();

        startCheck.run();
    }

    /** Dedicated Interactive 26dp Frosted Glass Sheet for Cookie & Credential Management */
    static void showCredentialSheet(Main m) {
        if (m.isFinishing() || m.isDestroyed()) return;
        final Handler ui = new Handler(Looper.getMainLooper());
        ScrollView sv = new ScrollView(m);
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(18));
        sv.addView(box);

        m.text(box, "Cookie 与访问凭证设置", 18, m.INK, true);
        final TextView tvMeta = m.text(box, cookieSummary(m), 12, m.ACCENT, true);
        tvMeta.setPadding(0, m.dp(4), 0, m.dp(12));

        // 1. Cookie Interactive Editor Card
        LinearLayout ckCard = new LinearLayout(m);
        ckCard.setOrientation(LinearLayout.VERTICAL);
        ckCard.setBackground(m.round(m.RECESSED, 0, 16));
        ckCard.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
        box.addView(ckCard, m.vParams(0, 12));

        LinearLayout ckHead = new LinearLayout(m);
        ckHead.setOrientation(LinearLayout.HORIZONTAL);
        ckHead.setGravity(Gravity.CENTER_VERTICAL);
        ckCard.addView(ckHead, m.vParams(0, 6));

        TextView ckTitle = m.text(ckHead, "会话 Cookie 字符串", 13.5f, m.INK, true);
        ckTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final boolean[] masked = {!getCookie(m).isEmpty()};
        final EditText etCookie = new EditText(m);
        final TextView toggleMaskBtn = m.text(ckHead, masked[0] ? "显示原文" : "隐藏原文", 11.5f, m.ACCENT, true);
        toggleMaskBtn.setBackground(m.round(m.ACCENT_SOFT, 0, 9));
        toggleMaskBtn.setPadding(m.dp(9), m.dp(4), m.dp(9), m.dp(4));

        etCookie.setMinLines(3);
        etCookie.setMaxLines(5);
        etCookie.setGravity(Gravity.TOP | Gravity.START);
        etCookie.setHint("粘贴 Cookie（如 session_id=xxx; uid=yyy，自动识别并清理 Cookie: 前缀）");
        etCookie.setText(getCookie(m));
        etCookie.setTextColor(m.INK);
        etCookie.setHintTextColor(m.MUTED);
        etCookie.setTextSize(12.5f);
        etCookie.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 12));
        etCookie.setPadding(m.dp(12), m.dp(9), m.dp(12), m.dp(9));
        Runnable applyMaskMode = () -> {
            if (masked[0]) {
                etCookie.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                toggleMaskBtn.setText("显示原文");
            } else {
                etCookie.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                toggleMaskBtn.setText("隐藏原文");
            }
        };
        applyMaskMode.run();
        toggleMaskBtn.setOnClickListener(v -> {
            masked[0] = !masked[0];
            applyMaskMode.run();
        });
        ckCard.addView(etCookie, m.vParams(0, 10));

        LinearLayout ckActs = new LinearLayout(m);
        ckActs.setOrientation(LinearLayout.HORIZONTAL);
        ckCard.addView(ckActs);

        Button btnPasteCk = m.styledButton(ckActs, "📋 粘贴剪贴板", m.ACCENT_SOFT, m.ACCENT, 0, 11, 10, 8, v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            try {
                android.content.ClipboardManager cm = m.getSystemService(android.content.ClipboardManager.class);
                if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) {
                    m.note("剪贴板为空");
                    return;
                }
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(m);
                String clip = normalizeCookie(cs == null ? "" : cs.toString());
                if (clip.isEmpty()) { m.note("剪贴板无有效文本"); return; }
                etCookie.setText(clip);
                setCookie(m, clip);
                tvMeta.setText(cookieSummary(m));
                m.note("已粘贴并更新 Cookie（共 " + countCookiePairs(clip) + " 项）");
                m.home();
            } catch (Throwable e) { m.note("粘贴失败"); }
        });
        btnPasteCk.setTextSize(12);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f);
        pLp.setMargins(0, 0, m.dp(6), 0);
        btnPasteCk.setLayoutParams(pLp);
        CraftViews.attachPressScale(btnPasteCk);

        Button btnSaveCk = m.styledButton(ckActs, "保存更新", m.ACCENT, m.ON_ACCENT, 0, 11, 10, 8, v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            String val = normalizeCookie(etCookie.getText().toString());
            setCookie(m, val);
            etCookie.setText(val);
            tvMeta.setText(cookieSummary(m));
            m.note(val.isEmpty() ? "Cookie 已清空" : ("Cookie 已更新（共 " + countCookiePairs(val) + " 项）"));
            m.home();
        });
        btnSaveCk.setTextSize(12);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sLp.setMargins(0, 0, m.dp(6), 0);
        btnSaveCk.setLayoutParams(sLp);
        CraftViews.attachPressScale(btnSaveCk);

        Button btnClearCk = m.styledButton(ckActs, "清空", m.ELEVATED, m.URGENT, m.HAIRLINE, 11, 10, 8, v -> {
            etCookie.setText("");
            setCookie(m, "");
            tvMeta.setText(cookieSummary(m));
            m.note("已清空本地 Cookie");
            m.home();
        });
        btnClearCk.setTextSize(12);

        // 2. GitHub Read-Only Token Quick Update & Connectivity Test
        LinearLayout tkCard = new LinearLayout(m);
        tkCard.setOrientation(LinearLayout.VERTICAL);
        tkCard.setBackground(m.round(m.RECESSED, 0, 16));
        tkCard.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
        box.addView(tkCard, m.vParams(0, 14));

        m.text(tkCard, "更新源 Token（私有仓库只读凭证）", 13.5f, m.INK, true);
        final TextView tkStatus = m.text(tkCard,
            getToken(m).isEmpty() ? "未填写 · 用于拉取私有仓库最新 APK" : ("当前已保存：" + maskTail(getToken(m))),
            11.5f, m.MUTED, false);
        tkStatus.setPadding(0, m.dp(3), 0, m.dp(8));

        EditText etTok = new EditText(m);
        etTok.setSingleLine(true);
        etTok.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etTok.setHint("github_pat_... 或 ghp_...");
        etTok.setText(getToken(m));
        etTok.setTextColor(m.INK);
        etTok.setHintTextColor(m.MUTED);
        etTok.setTextSize(12.5f);
        etTok.setBackground(m.round(m.ELEVATED, m.HAIRLINE, 12));
        etTok.setPadding(m.dp(12), m.dp(9), m.dp(12), m.dp(9));
        tkCard.addView(etTok, m.vParams(0, 8));

        LinearLayout tkActs = new LinearLayout(m);
        tkActs.setOrientation(LinearLayout.HORIZONTAL);
        tkCard.addView(tkActs);

        Button btnSaveTk = m.styledButton(tkActs, "保存 Token", m.ACCENT_SOFT, m.ACCENT, 0, 11, 10, 8, v -> {
            String val = etTok.getText().toString().trim();
            setToken(m, val);
            tkStatus.setText(val.isEmpty() ? "已清空 Token" : ("已保存：" + maskTail(val)));
            tvMeta.setText(cookieSummary(m));
            m.note(val.isEmpty() ? "Token 已清空" : "已更新只读 Token");
            m.home();
        });
        btnSaveTk.setTextSize(12);
        LinearLayout.LayoutParams t1Lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        t1Lp.setMargins(0, 0, m.dp(8), 0);
        btnSaveTk.setLayoutParams(t1Lp);

        Button btnTestTk = m.styledButton(tkActs, "⚡ 测试连通", m.ELEVATED, m.INK, m.HAIRLINE, 11, 10, 8, v -> {
            String val = etTok.getText().toString().trim();
            if (!val.isEmpty()) setToken(m, val);
            final String tok = getToken(m);
            final String repo = getRepo(m);
            tkStatus.setText("正在验证连接…");
            tkStatus.setTextColor(m.ACCENT);
            new Thread(() -> {
                try {
                    ReleaseInfo info = fetchLatestRelease(repo, tok);
                    ui.post(() -> {
                        if (m.isFinishing() || m.isDestroyed()) return;
                        tkStatus.setText("✓ 凭证有效 · 远端最新 v" + info.versionName + " (#" + info.versionCode + ")");
                        tkStatus.setTextColor(m.ACCENT);
                    });
                } catch (Throwable err) {
                    ui.post(() -> {
                        if (m.isFinishing() || m.isDestroyed()) return;
                        tkStatus.setText("✕ " + (err.getMessage() != null ? err.getMessage() : "连接失败"));
                        tkStatus.setTextColor(m.URGENT);
                    });
                }
            }).start();
        });
        btnTestTk.setTextSize(12);
        btnTestTk.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final AlertDialog d = CraftViews.createGlassSheet(m, m.th, m.liquidGlass, sv, true, true);
        Button doneBtn = m.styledButton(box, "完成", m.ACCENT, m.ON_ACCENT, 0, 14, 14, 11, v -> d.dismiss());
        doneBtn.setLayoutParams(m.vParams(0, 0));
        CraftViews.attachPressScale(doneBtn);
        m.trackDialog(d);
        d.show();
    }
}
