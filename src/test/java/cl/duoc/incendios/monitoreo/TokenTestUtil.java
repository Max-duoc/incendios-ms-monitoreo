package cl.duoc.incendios.monitoreo;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

public final class TokenTestUtil {

    public static final String SECRETO = "secreto-solo-para-tests-0123456789-abcdef";

    private TokenTestUtil() {
    }

    public static String token(String rol) {
        return token(rol, "ms-usuarios", Instant.now().plusSeconds(3600));
    }

    public static String token(String rol, String emisor, Instant expira) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(emisor).subject("7").claim("email", "x@incendios.cl").claim("rol", rol)
                    .issueTime(new Date()).expirationTime(Date.from(expira)).build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(SECRETO.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static String bearer(String rol) {
        return "Bearer " + token(rol);
    }
}
