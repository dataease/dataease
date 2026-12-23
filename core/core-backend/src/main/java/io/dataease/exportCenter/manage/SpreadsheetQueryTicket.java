package io.dataease.exportCenter.manage;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import io.dataease.dao.auto.entity.CoreExportTask;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.utils.RsaUtils;

import java.util.Date;

/** 所有节点用同一部署密钥验签，凭据只授权一个任务的一轮取数。 */
record SpreadsheetQueryTicket(String taskId, Long uid, String machine, Long accepted) {
    private static final String AUDIENCE = "spreadsheet-export-query";

    static String issue(CoreExportTask task, int timeoutMs) {
        return JWT.create().withAudience(AUDIENCE).withSubject(task.getId())
                .withClaim("uid", task.getUserId()).withClaim("machine", task.getExportMachineName())
                .withClaim("accepted", task.getExportTime())
                .withExpiresAt(new Date(System.currentTimeMillis() + timeoutMs))
                .sign(Algorithm.HMAC256(RsaUtils.spreadsheetQueryTokenSecret()));
    }

    static SpreadsheetQueryTicket verify(String token) {
        if (token == null || token.isBlank() || token.length() > 4096) throw denied();
        try {
            var jwt = JWT.require(Algorithm.HMAC256(RsaUtils.spreadsheetQueryTokenSecret()))
                    .withAudience(AUDIENCE).build().verify(token);
            var ticket = new SpreadsheetQueryTicket(jwt.getSubject(), jwt.getClaim("uid").asLong(),
                    jwt.getClaim("machine").asString(), jwt.getClaim("accepted").asLong());
            if (jwt.getExpiresAt() == null || ticket.taskId == null || ticket.uid == null
                    || ticket.machine == null || ticket.accepted == null) throw denied();
            return ticket;
        } catch (JWTVerificationException invalid) {
            throw denied();
        }
    }

    static DEException denied() {
        return DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
    }
}
