package com.it1f26;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Square POS API（iPhone Tap to Pay）＋ Tailscale Serve 連携用のPCローカル設定を管理するクラス。
 * GAS同期（fetchAllFromGas）で config テーブルが上書きされても設定が消えないよう、
 * pos.db と同じフォルダの cashless.properties に保存する。
 */
public class CashlessConfig {

    private static final String CONFIG_FILE_NAME = "cashless.properties";
    private static final String TOKEN_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern SELF_DNS_PATTERN = Pattern.compile(
            "\"Self\"\\s*:\\s*\\{.*?\"DNSName\"\\s*:\\s*\"([^\"]+)\"",
            Pattern.DOTALL);

    public String squareApplicationId = "";
    public String publicBaseUrl = "";
    public int bridgePort = 8765;
    public String tenderTypes = "CREDIT_CARD";
    public boolean skipReceipt = true;
    public boolean autoReturn = true;
    public boolean clearDefaultFees = true;
    public String bridgeToken = "";

    public static Path getConfigFilePath() {
        return DatabaseManager.getDataDirectory().resolve(CONFIG_FILE_NAME);
    }

    public static CashlessConfig load() {
        CashlessConfig cfg = new CashlessConfig();
        Properties props = new Properties();
        Path file = getConfigFilePath();
        boolean fileExists = Files.isRegularFile(file);

        if (fileExists) {
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                System.err.println("cashless.properties 読み込みエラー: " + e.getMessage());
            }
        }

        cfg.squareApplicationId = firstNonBlank(
                props.getProperty("square_application_id"),
                DatabaseManager.getConfigString("square_application_id", ""));

        cfg.publicBaseUrl = normalizeBaseUrl(firstNonBlank(
                props.getProperty("cashless_public_base_url"),
                DatabaseManager.getConfigString("cashless_public_base_url", "")));

        cfg.bridgePort = parsePort(
                props.getProperty("cashless_bridge_port"),
                DatabaseManager.getConfigInt("cashless_bridge_port", 8765));

        cfg.tenderTypes = firstNonBlank(
                props.getProperty("square_tender_types"),
                DatabaseManager.getConfigString("square_tender_types", "CREDIT_CARD"));

        cfg.skipReceipt = parseBool(
                props.getProperty("square_skip_receipt"),
                parseBool(DatabaseManager.getConfigString("square_skip_receipt", "true"), true));

        cfg.autoReturn = parseBool(
                props.getProperty("square_auto_return"),
                parseBool(DatabaseManager.getConfigString("square_auto_return", "true"), true));

        cfg.clearDefaultFees = parseBool(
                props.getProperty("square_clear_default_fees"),
                parseBool(DatabaseManager.getConfigString("square_clear_default_fees", "true"), true));

        cfg.bridgeToken = firstNonBlank(
                props.getProperty("cashless_bridge_token"),
                "");

        if (cfg.bridgeToken.isEmpty()) {
            cfg.bridgeToken = generateToken(16);
            try {
                cfg.save();
            } catch (IOException e) {
                System.err.println("cashless.properties 初期保存エラー: " + e.getMessage());
            }
        }

        return cfg;
    }

    public void save() throws IOException {
        Path file = getConfigFilePath();
        Files.createDirectories(file.getParent());

        this.squareApplicationId = this.squareApplicationId == null ? "" : this.squareApplicationId.trim();
        this.publicBaseUrl = normalizeBaseUrl(this.publicBaseUrl);
        if (this.bridgePort < 1024 || this.bridgePort > 65535) {
            this.bridgePort = 8765;
        }
        this.tenderTypes = (this.tenderTypes == null || this.tenderTypes.isBlank())
                ? "CREDIT_CARD"
                : this.tenderTypes.trim();
        if (this.bridgeToken == null || this.bridgeToken.isBlank()) {
            this.bridgeToken = generateToken(16);
        }

        Properties props = new Properties();
        props.setProperty("square_application_id", this.squareApplicationId);
        props.setProperty("cashless_public_base_url", this.publicBaseUrl);
        props.setProperty("cashless_bridge_port", String.valueOf(this.bridgePort));
        props.setProperty("square_tender_types", this.tenderTypes);
        props.setProperty("square_skip_receipt", String.valueOf(this.skipReceipt));
        props.setProperty("square_auto_return", String.valueOf(this.autoReturn));
        props.setProperty("square_clear_default_fees", String.valueOf(this.clearDefaultFees));
        props.setProperty("cashless_bridge_token", this.bridgeToken);

        try (OutputStream out = Files.newOutputStream(file)) {
            props.store(out, "SchoolFesPosSystem Cashless (Square POS API + Tailscale) Settings");
        }
    }

    public boolean isSquareReady() {
        return !squareApplicationId.isBlank() && publicBaseUrl.startsWith("https://");
    }

    public String getCallbackUrl() {
        if (publicBaseUrl.isBlank()) {
            return "";
        }
        return publicBaseUrl + "/callback";
    }

    public String getMobileBridgeUrl() {
        if (publicBaseUrl.isBlank()) {
            return "http://127.0.0.1:" + bridgePort + "/?token=" + bridgeToken;
        }
        return publicBaseUrl + "/?token=" + bridgeToken;
    }

    public String getTailscaleServeCommand() {
        return "tailscale serve --bg " + bridgePort;
    }

    public List<String> getTenderTypeList() {
        List<String> list = new ArrayList<>();
        if (tenderTypes != null) {
            for (String part : tenderTypes.split(",")) {
                String cleaned = part.trim().toUpperCase();
                if (!cleaned.isEmpty()) {
                    list.add(cleaned);
                }
            }
        }
        if (list.isEmpty()) {
            list.add("CREDIT_CARD");
        }
        return list;
    }

    public static String generateToken(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(TOKEN_CHARS.charAt(RANDOM.nextInt(TOKEN_CHARS.length())));
        }
        return sb.toString();
    }

    /**
     * PCにインストールされた Tailscale CLI から自身の MagicDNS HTTPS URL を自動取得する。
     * 取得できない場合は空文字を返す。
     */
    public static String detectTailscaleHttpsUrl() {
        for (String exe : tailscaleCliCandidates()) {
            String url = detectWithCli(exe);
            if (!url.isEmpty()) {
                return url;
            }
        }
        return "";
    }

    private static List<String> tailscaleCliCandidates() {
        List<String> list = new ArrayList<>();
        list.add("tailscale");
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            String pf = System.getenv("ProgramFiles");
            list.add(Path.of(pf != null && !pf.isBlank() ? pf : "C:\\Program Files", "Tailscale", "tailscale.exe").toString());
        } else if (os.contains("mac")) {
            list.add("/Applications/Tailscale.app/Contents/MacOS/Tailscale");
        }
        return list;
    }

    private static String detectWithCli(String exe) {
        Process process = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(exe, "status", "--json");
            pb.redirectErrorStream(true);
            process = pb.start();
            Process p = process;
            // 出力が大きい（ピア多数）とパイプが詰まって終了しないため、別スレッドで読み切る
            CompletableFuture<byte[]> outputFuture = CompletableFuture.supplyAsync(() -> {
                try (InputStream in = p.getInputStream()) {
                    return in.readAllBytes();
                } catch (IOException e) {
                    return new byte[0];
                }
            });
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                return "";
            }
            if (process.exitValue() != 0) {
                return "";
            }
            String output = new String(outputFuture.get(2, TimeUnit.SECONDS), StandardCharsets.UTF_8);
            Matcher matcher = SELF_DNS_PATTERN.matcher(output);
            if (matcher.find()) {
                String dns = matcher.group(1).trim();
                while (dns.endsWith(".")) {
                    dns = dns.substring(0, dns.length() - 1);
                }
                if (!dns.isEmpty()) {
                    return "https://" + dns.toLowerCase();
                }
            }
        } catch (Exception ignored) {
            // Tailscale CLI 未導入または未起動時は空文字を返す
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
        return "";
    }

    public static String normalizeBaseUrl(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.trim().isEmpty()) {
            return a.trim();
        }
        return b == null ? "" : b.trim();
    }

    private static int parsePort(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int p = Integer.parseInt(raw.trim());
            return (p >= 1024 && p <= 65535) ? p : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static boolean parseBool(String raw, boolean fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String s = raw.trim().toLowerCase();
        if ("true".equals(s) || "1".equals(s) || "yes".equals(s)) {
            return true;
        }
        if ("false".equals(s) || "0".equals(s) || "no".equals(s)) {
            return false;
        }
        return fallback;
    }
}
