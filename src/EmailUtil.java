import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.UUID;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.SSLSocketFactory;

public class EmailUtil {
    private static final String FALLBACK_SMTP_HOST = "smtp.gmail.com";
    private static final String FALLBACK_SMTP_PORT = "587";
    private static final int SOCKET_TIMEOUT_MS = 5000;
    private static final String FALLBACK_SMTP_FROM_NAME = "StudyFlow";
    private static final ExecutorService MAIL_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "studyflow-mailer");
        t.setDaemon(true);
        return t;
    });
    private static final Properties CONFIG = loadConfig();

    private EmailUtil() {
    }

    public static String sendVerificationEmail(String email, String name, String code, String token) {
        String link = baseUrl() + "/verify?token=" + token;
        String subject = "Verify your StudyFlow account";
        String body = "Hi " + safe(name) + ",\n\n"
            + "Your StudyFlow verification code is: " + code + "\n"
            + "Verification link: " + link + "\n\n"
            + "This code is valid for 15 minutes.\n"
            + "Generated at: " + LocalDateTime.now() + "\n";
        return sendAsync(email, subject, body);
    }

    public static String sendResetEmail(String email, String name, String code, String token) {
        String link = baseUrl() + "/reset-password.html?token=" + token + "&email=" + email;
        String subject = "Reset your StudyFlow password";
        String body = "Hi " + safe(name) + ",\n\n"
            + "Your StudyFlow reset code is: " + code + "\n"
            + "Reset link: " + link + "\n\n"
            + "This code is valid for 15 minutes.\n"
            + "Generated at: " + LocalDateTime.now() + "\n";
        return sendAsync(email, subject, body);
    }

    private static String baseUrl() {
        String value = config("STUDYFLOW_BASE_URL");
        if (value == null || value.trim().isEmpty()) {
            return "http://localhost:8080/StudyFlow";
        }
        return value.trim();
    }

    private static String safe(String name) {
        return name == null || name.trim().isEmpty() ? "Learner" : name.trim();
    }

    private static void logEmail(String email, String subject, String body) {
        System.out.println("\n=== StudyFlow Mail (dev mode) ===");
        System.out.println("To: " + email);
        System.out.println("Subject: " + subject);
        System.out.println(body);
        System.out.println("=== End Mail ===\n");
    }

    private static String send(String to, String subject, String body) {
        if (!smtpEnabled()) {
            logEmail(to, subject, body);
            return "fallback";
        }
        try {
            sendSmtp(to, subject, body);
            System.out.println("StudyFlow SMTP sent to " + to);
            return "sent";
        } catch (Exception e) {
            System.err.println("StudyFlow SMTP send failed: " + e.getMessage());
            logEmail(to, subject, body);
            return "fallback";
        }
    }

    private static String sendAsync(String to, String subject, String body) {
        MAIL_EXECUTOR.submit(() -> send(to, subject, body));
        return smtpEnabled() ? "queued" : "fallback";
    }

    public static boolean isSmtpConfigured() {
        return smtpEnabled();
    }

    private static boolean smtpEnabled() {
        String enabled = envOrDefault("STUDYFLOW_SMTP_ENABLED", "false");
        if ("true".equalsIgnoreCase(enabled) || "1".equals(enabled)) {
            return true;
        }
        String user = config("STUDYFLOW_SMTP_USER");
        String pass = config("STUDYFLOW_SMTP_PASS");
        return user != null && !user.trim().isEmpty() && pass != null && !pass.trim().isEmpty();
    }

    private static String envOrDefault(String key, String fallback) {
        String v = config(key);
        return (v == null || v.trim().isEmpty()) ? fallback : v.trim();
    }

    private static String envRequired(String key) {
        String value = config(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException("Missing required env var: " + key);
        }
        return value.trim();
    }

    private static boolean boolEnv(String key, boolean fallback) {
        String value = config(key);
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        String normalized = value.trim();
        return "true".equalsIgnoreCase(normalized) || "1".equals(normalized) || "yes".equalsIgnoreCase(normalized);
    }

    private static void sendSmtp(String to, String subject, String body) {
        String host = envOrDefault("STUDYFLOW_SMTP_HOST", FALLBACK_SMTP_HOST);
        int port = Integer.parseInt(envOrDefault("STUDYFLOW_SMTP_PORT", FALLBACK_SMTP_PORT));
        String user = envRequired("STUDYFLOW_SMTP_USER");
        String pass = envRequired("STUDYFLOW_SMTP_PASS");
        String from = envOrDefault("STUDYFLOW_SMTP_FROM", user);
        String fromName = envOrDefault("STUDYFLOW_SMTP_FROM_NAME", FALLBACK_SMTP_FROM_NAME);
        boolean useStartTls = boolEnv("STUDYFLOW_SMTP_STARTTLS", port == 587);

        try {
            Socket socket;
            if (port == 465) {
                socket = SSLSocketFactory.getDefault().createSocket(host, port);
            } else {
                socket = new Socket(host, port);
            }
            socket.setSoTimeout(SOCKET_TIMEOUT_MS);

            try (Socket s = socket;
                 BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                 BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8))) {
                expectCode(in, 220);
                cmd(out, "EHLO studyflow.local");
                expectCode(in, 250);

                if (useStartTls && port != 465) {
                    cmd(out, "STARTTLS");
                    expectCode(in, 220);

                    SSLSocketFactory sslFactory = (SSLSocketFactory) SSLSocketFactory.getDefault();
                    try (Socket tlsSocket = sslFactory.createSocket(s, host, port, true);
                         BufferedReader tlsIn = new BufferedReader(new InputStreamReader(tlsSocket.getInputStream(), StandardCharsets.UTF_8));
                         BufferedWriter tlsOut = new BufferedWriter(new OutputStreamWriter(tlsSocket.getOutputStream(), StandardCharsets.UTF_8))) {
                        tlsSocket.setSoTimeout(SOCKET_TIMEOUT_MS);
                        sendAuthenticatedMessage(tlsIn, tlsOut, user, pass, from, fromName, to, subject, body);
                        return;
                    }
                }

                sendAuthenticatedMessage(in, out, user, pass, from, fromName, to, subject, body);
            }
        } catch (Exception e) {
            throw new IllegalStateException("SMTP mail send failed. Check SMTP env config and provider settings.", e);
        }
    }

    private static void sendAuthenticatedMessage(
        BufferedReader in,
        BufferedWriter out,
        String user,
        String pass,
        String from,
        String fromName,
        String to,
        String subject,
        String body
    ) throws Exception {
        cmd(out, "EHLO studyflow.local");
        expectCode(in, 250);

        cmd(out, "AUTH LOGIN");
        expectCode(in, 334);
        cmd(out, b64(user));
        expectCode(in, 334);
        cmd(out, b64(pass));
        expectCode(in, 235);

        cmd(out, "MAIL FROM:<" + from + ">");
        expectCode(in, 250);
        cmd(out, "RCPT TO:<" + to + ">");
        expectCode(in, 250, 251);
        cmd(out, "DATA");
        expectCode(in, 354);

        String msg = "From: " + fromName + " <" + from + ">\r\n"
            + "To: <" + to + ">\r\n"
            + "Reply-To: " + fromName + " <" + from + ">\r\n"
            + "Date: " + ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME) + "\r\n"
            + "Message-ID: <" + UUID.randomUUID() + "@studyflow.local>\r\n"
            + "Subject: " + subject + "\r\n"
            + "MIME-Version: 1.0\r\n"
            + "Content-Type: text/plain; charset=UTF-8\r\n"
            + "Content-Transfer-Encoding: 8bit\r\n"
            + "\r\n"
            + body.replace("\n.", "\n..") + "\r\n.\r\n";
        out.write(msg);
        out.flush();
        expectCode(in, 250);

        cmd(out, "QUIT");
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private static void cmd(BufferedWriter out, String line) throws Exception {
        out.write(line + "\r\n");
        out.flush();
    }

    private static void expectCode(BufferedReader in, int... expectedCodes) throws Exception {
        String first = in.readLine();
        if (first == null) {
            throw new IllegalStateException("SMTP server closed connection");
        }
        int code = parseCode(first);
        String last = first;
        // SMTP can send multi-line responses like "250-..." followed by "250 ...".
        if (first.length() >= 4 && first.charAt(3) == '-') {
            String prefix = first.substring(0, 3);
            String line;
            while ((line = in.readLine()) != null) {
                last = line;
                if (line.startsWith(prefix + " ")) {
                    break;
                }
            }
        }
        for (int expected : expectedCodes) {
            if (code == expected) {
                return;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < expectedCodes.length; i++) {
            if (i > 0) sb.append("/");
            sb.append(expectedCodes[i]);
        }
        throw new IllegalStateException("Unexpected SMTP response: " + last + ", expected " + sb.toString());
    }

    private static int parseCode(String line) {
        if (line.length() < 3) {
            return -1;
        }
        try {
            return Integer.parseInt(line.substring(0, 3));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static Properties loadConfig() {
        Properties p = new Properties();
        try (InputStream in = EmailUtil.class.getClassLoader().getResourceAsStream("studyflow.properties")) {
            if (in != null) {
                p.load(in);
            }
        } catch (Exception e) {
            System.err.println("StudyFlow: unable to load studyflow.properties: " + e.getMessage());
        }

        // Fallback for environments where classpath resource lookup does not resolve as expected.
        String catalinaBase = System.getProperty("catalina.base");
        if (catalinaBase != null && !catalinaBase.trim().isEmpty()) {
            File file = new File(catalinaBase, "webapps/StudyFlow/WEB-INF/classes/studyflow.properties");
            if (file.exists()) {
                try (InputStream in = new FileInputStream(file)) {
                    p.load(in);
                } catch (Exception e) {
                    System.err.println("StudyFlow: unable to load file config " + file.getAbsolutePath() + ": " + e.getMessage());
                }
            }
        }
        return p;
    }

    private static String config(String key) {
        String env = System.getenv(key);
        if (env != null && !env.trim().isEmpty()) {
            return env.trim();
        }
        String prop = System.getProperty(key);
        if (prop != null && !prop.trim().isEmpty()) {
            return prop.trim();
        }
        String file = CONFIG.getProperty(key);
        return file == null ? null : file.trim();
    }
}
