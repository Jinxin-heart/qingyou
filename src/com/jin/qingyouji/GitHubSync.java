package com.jin.qingyouji;

import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Optional sync to a user-owned GitHub private repository (off by default).
 * Single file data.json in the repo root via the GitHub Contents API.
 * This is the ONLY network use in the app. The token is read from the
 * separate private sync-config file and is never logged or exported.
 */
public final class GitHubSync {
    private GitHubSync() {}

    public static final String DATA_PATH = "data.json";

    public static final class Remote {
        public boolean exists;
        public String sha = "";
        public String content = "";
    }

    public static final class SyncException extends Exception {
        public final int code;
        SyncException(int code, String message) {
            super(message);
            this.code = code;
        }
    }

    private static String apiUrl(JSONObject cfg, String path) throws Exception {
        String owner = cfg.optString("username", "").trim();
        String repo = cfg.optString("repo", "qingyou-data").trim();
        String branch = cfg.optString("branch", "main").trim();
        if (branch.isEmpty()) branch = "main";
        return "https://api.github.com/repos/"
                + URLEncoder.encode(owner, "UTF-8")
                + "/" + URLEncoder.encode(repo, "UTF-8")
                + "/contents/" + path
                + "?ref=" + URLEncoder.encode(branch, "UTF-8");
    }

    public static boolean isConfigured(JSONObject cfg) {
        return cfg != null && cfg.optBoolean("enabled", false)
                && validName(cfg.optString("username", ""))
                && validName(cfg.optString("repo", "qingyou-data"))
                && !cfg.optString("token", "").trim().isEmpty();
    }

    /** GitHub owner/repo names: letters, digits, dot, dash, underscore. */
    public static boolean validName(String v) {
        if (v == null) return false;
        v = v.trim();
        if (v.isEmpty() || v.length() > 100) return false;
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_';
            if (!ok) return false;
        }
        return true;
    }

    private static HttpURLConnection open(JSONObject cfg, String url, String method)
            throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
        conn.setRequestProperty("Authorization",
                "Bearer " + cfg.optString("token", "").trim());
        conn.setRequestProperty("User-Agent", "Qingyouji-Android");
        return conn;
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            bos.write(buf, 0, n);
            if (bos.size() > 20 * 1024 * 1024) throw new SyncException(-1, "远程文件过大");
        }
        in.close();
        return bos.toString("UTF-8");
    }

    private static String errorFor(int code) {
        if (code == 401) return "Token 无效或已过期（401），请检查后重试";
        if (code == 403) return "GitHub 拒绝访问（403）：Token 权限不足或触发限流";
        if (code == 404) return "找不到仓库/分支（404）：请确认私有仓库已创建、Token 有该仓库权限";
        if (code == 409 || code == 422) return "远程文件已被其他设备更新（" + code + "），请重新同步";
        return "GitHub 返回错误 " + code;
    }

    /** GET data.json; exists=false when the file is not there yet. */
    public static Remote fetch(JSONObject cfg) throws Exception {
        HttpURLConnection conn = open(cfg, apiUrl(cfg, DATA_PATH), "GET");
        try {
            int code = conn.getResponseCode();
            Remote remote = new Remote();
            if (code == 404) {
                // Could be missing file or missing repo; a PUT will surface repo errors.
                remote.exists = false;
                return remote;
            }
            if (code != 200) throw new SyncException(code, errorFor(code));
            JSONObject body = new JSONObject(readAll(conn.getInputStream()));
            remote.exists = true;
            remote.sha = body.optString("sha", "");
            String encoded = body.optString("content", "").replace("\n", "");
            if (encoded.trim().isEmpty()) {
                // GitHub omits content for files over ~1MB; never treat
                // that as an empty data set and overwrite local data.
                throw new SyncException(-1,
                        "远程 data.json 内容为空（文件可能过大），已停止同步，本地数据未改动");
            }
            remote.content = new String(
                    Base64.decode(encoded, Base64.DEFAULT), StandardCharsets.UTF_8);
            if (remote.content.trim().isEmpty()) {
                throw new SyncException(-1,
                        "远程 data.json 内容为空，已停止同步，本地数据未改动");
            }
            return remote;
        } finally {
            conn.disconnect();
        }
    }

    /** PUT a file (create when sha empty, update otherwise). Returns new sha. */
    public static String put(JSONObject cfg, String path, String content,
                             String sha, String message) throws Exception {
        String branch = cfg.optString("branch", "main").trim();
        if (branch.isEmpty()) branch = "main";
        JSONObject body = new JSONObject();
        body.put("message", message);
        body.put("content", Base64.encodeToString(
                content.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
        body.put("branch", branch);
        if (sha != null && !sha.isEmpty()) body.put("sha", sha);
        if (content == null || content.trim().isEmpty()) {
            throw new SyncException(-1, "要同步的内容为空，已停止上传");
        }
        HttpURLConnection conn = open(cfg, apiUrl(cfg, path), "PUT");
        try {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            OutputStream out = conn.getOutputStream();
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.close();
            int code = conn.getResponseCode();
            if (code != 200 && code != 201) throw new SyncException(code, errorFor(code));
            JSONObject resp = new JSONObject(readAll(conn.getInputStream()));
            JSONObject contentObj = resp.optJSONObject("content");
            return contentObj == null ? "" : contentObj.optString("sha", "");
        } finally {
            conn.disconnect();
        }
    }
}
