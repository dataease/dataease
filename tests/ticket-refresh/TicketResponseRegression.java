package io.dataease.share.manage;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.xpack.share.request.TicketCreator;
import io.dataease.result.ResultResponseBodyAdvice;
import io.dataease.share.server.ShareTicketServer;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Exercise real MVC negotiation and JSON wrapping without writing to a database. */
public class TicketResponseRegression {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String TICKET = "中文 & <标记> \"示例\"";
    private static int saves;

    private static void verify(MockMvc mvc, String accept, boolean allowed) throws Exception {
        int before = saves;
        var request = post("/ticket/saveTicket").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsBytes(Map.of("uuid", "fixture", "ticket", TICKET)));
        if (!accept.isEmpty()) {
            request.accept(accept);
        }
        var response = mvc.perform(request).andReturn().getResponse();
        if (!allowed) {
            if (response.getStatus() != 406 || saves != before) {
                throw new AssertionError("Unsupported Accept must be rejected before saving: " + accept);
            }
            return;
        }
        if (response.getStatus() != 200 || saves != before + 1 ||
                !MediaType.APPLICATION_JSON.equalsTypeAndSubtype(MediaType.parseMediaType(response.getContentType()))) {
            throw new AssertionError("Expected one save and JSON response for Accept: " + accept);
        }
        var data = JSON.readTree(response.getContentAsByteArray()).path("data");
        if (!TICKET.equals(data.textValue())) {
            throw new AssertionError("Expected original ticket in a single JSON envelope");
        }
    }

    public static void main(String[] args) throws Exception {
        var server = new ShareTicketServer();
        ReflectionTestUtils.setField(server, "shareTicketManage", new ShareTicketManage() {
            @Override
            public String saveTicket(TicketCreator creator) {
                saves++;
                return creator.getTicket();
            }
        });
        var mvc = MockMvcBuilders.standaloneSetup(server)
                .setControllerAdvice(new ResultResponseBodyAdvice()).build();
        for (String accept : List.of("", "*/*", "application/json", "application/json, text/plain, */*")) {
            verify(mvc, accept, true);
        }
        for (String accept : List.of("text/html", "application/xml", "text/plain")) {
            verify(mvc, accept, false);
        }
        System.out.println("PASS: Ticket JSON response and rejection before save");
    }
}
