package nas.middleware;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;

final class TokenUtil {
    private static final String ALGORITHM = "HmacSHA256";

    static String issue(String payload, byte[] secret) {
        return encode(payload.getBytes(StandardCharsets.UTF_8)) + "." + encode(sign(payload, secret));
    }

    static Optional<String> verify(String token, byte[] secret) {
        int separator = token.lastIndexOf('.');
        if (separator < 1 || separator == token.length() - 1) return Optional.empty();
        try {
            String encodedPayload = token.substring(0, separator);
            String encodedSignature = token.substring(separator + 1);
            byte[] payloadBytes = decode(encodedPayload);
            byte[] signature = decode(encodedSignature);
            if (!encodedPayload.equals(encode(payloadBytes)) || !encodedSignature.equals(encode(signature))) {
                return Optional.empty();
            }
            String payload = new String(payloadBytes, StandardCharsets.UTF_8);
            return MessageDigest.isEqual(sign(payload, secret), signature)
                    ? Optional.of(payload)
                    : Optional.empty();
        } catch (IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    private static byte[] sign(String payload, byte[] secret) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("HMAC-SHA-256 is unavailable", error);
        }
    }

    private static String encode(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private static byte[] decode(String value) {
        return Base64.getUrlDecoder().decode(value);
    }

    private TokenUtil() {}
}
