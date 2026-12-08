package io.dataease.ai.engine.conversation;

import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.support.AiErrors;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Identify a lost in-memory editor after a restart on the same listening endpoint.
 * These hints only classify a missing session. They cannot authorize access to any data.
 */
final class EditorConversationRoute {
    private static final Pattern ID = Pattern.compile("([a-f0-9]{16})\\.([a-f0-9]{12})\\.([a-f0-9]{32})\\.([a-f0-9]{16})\\.([a-f0-9]{16})");
    private final String process = random().substring(0, 12);
    private final String node;

    EditorConversationRoute(long machineId) {
        String host;
        try {
            var local = InetAddress.getLocalHost();
            host = local.getHostName() + "/" + local.getHostAddress();
        } catch (UnknownHostException unavailable) {
            host = random(); // Without a stable host, another process cannot confirm loss.
        }
        node = machineId + "/" + host;
    }

    private String endpoint() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes servlet) {
            var request = servlet.getRequest();
            return hash(node, request.getLocalAddr() + "/" + request.getLocalPort());
        }
        return hash(node, process);
    }

    String create(AiAccess.Identity owner, String editor) {
        String nonce = random();
        return String.join(".", endpoint(), process, nonce, hash(nonce, AiAccess.binding(owner)), hash(nonce, editor));
    }

    void requireOrigin(String id) {
        var match = ID.matcher(id);
        // Legacy editors had only a process marker. A different process cannot infer their fate.
        if (id.length() == 45 && id.charAt(8) == '.' || match.matches() && !match.group(1).equals(endpoint()))
            throw AiErrors.error("execution_route_unavailable");
    }

    boolean confirmsLoss(String id, AiAccess.Identity owner, String editor, Boolean expiredHere) {
        var match = ID.matcher(id);
        if (!match.matches() || !matchesOwner(match, owner)) return false;
        String nonce = match.group(3);
        if (editor != null && !match.group(5).equals(hash(nonce, editor))) return false;
        if (!process.equals(match.group(2))) return true;
        if (expiredHere == null) throw AiErrors.error("execution_route_unavailable");
        return expiredHere;
    }

    boolean matchesOwner(String id, AiAccess.Identity owner) {
        var match = ID.matcher(id);
        return match.matches() && matchesOwner(match, owner);
    }

    private boolean matchesOwner(Matcher match, AiAccess.Identity owner) {
        return match.group(4).equals(hash(match.group(3), AiAccess.binding(owner)));
    }

    private static String random() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String hash(String salt, String value) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest((salt + ":" + value).getBytes(StandardCharsets.UTF_8)), 0, 8);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
