package io.dataease.ai.server;

import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.configuration.AiModelTestManage;
import io.dataease.ai.support.AiErrors;

import io.dataease.api.ai.config.AiConfigurationApi;
import io.dataease.auth.ConfigurationSecurity;
import io.dataease.constant.LogOT;
import io.dataease.constant.LogST;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.log.DeLog;
import io.dataease.api.ai.config.AiConfigDtos.*;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/ai")
public class AiConfigurationServer implements AiConfigurationApi {
    private final AiConfigurationManage manage;
    private final AiModelTestManage tests;
    public AiConfigurationServer(AiConfigurationManage manage, AiModelTestManage tests) { this.manage = manage; this.tests = tests; }
    public Settings settings() { return manage.querySettings(); }
    @DeLog(ot = LogOT.MODIFY, st = LogST.AI_SETTINGS)
    public Settings saveSettings(SettingsChange change) { return manage.saveSettings(change); }
    public Impact settingsImpact(Long defaultModelId, Boolean enabled) {
        if (enabled == null) throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        return manage.impact("SETTINGS", "" + defaultModelId + ":" + enabled);
    }
    public Page<Model> models(String search, int page, int size) { return manage.list(search, page, size); }
    public Model model(Long id) { return manage.detail(id); }
    public Draft draft() { return manage.draft(); }
    @ConfigurationSecurity(encryptedRequest = true)
    public List<String> discover(Candidate c) { return tests.discover(c); }
    @ConfigurationSecurity(encryptedRequest = true)
    public TestResult test(Candidate c) { return tests.test(c, false); }
    public TestResult testSaved(Long id) {
        Model m = manage.detail(id); Candidate c = new Candidate();
        c.setId(id); c.setExpectedVersion(m.rowVersion()); c.setExpectedConfigRevision(m.configRevision());
        c.setProvider(m.provider()); c.setBaseUrl(m.baseUrl()); c.setModelIdentifier(m.modelIdentifier());
        return tests.test(c, true);
    }
    @ConfigurationSecurity(encryptedRequest = true)
    @DeLog(id = "#p0.id", ot = LogOT.CREATE, st = LogST.AI_MODEL)
    public Model create(Candidate c) { return manage.save(c, true); }
    @ConfigurationSecurity(encryptedRequest = true)
    @DeLog(id = "#p0", ot = LogOT.MODIFY, st = LogST.AI_MODEL)
    public Model edit(Long id, Candidate c) { if (!Objects.equals(id, c.getId())) throw AiErrors.error("invalid"); return manage.save(c, false); }
    public Impact impact(Long id, String action) {
        if (action == null) throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        if (!Set.of("DELETE", "DISABLE").contains(action)) throw AiErrors.error("invalid");
        return manage.impact(action, "" + id);
    }
    @DeLog(id = "#p0", ot = LogOT.MODIFY, st = LogST.AI_MODEL)
    public void enabled(Long id, ModelAction action) { manage.action(id, action, false); }
    @DeLog(id = "#p0", ot = LogOT.DELETE, st = LogST.AI_MODEL)
    public void delete(Long id, ModelAction action) { manage.action(id, action, true); }
    public OrgPage organizations(String search) { return manage.organizations(search); }
    public List<Org> selection(String search) { return manage.organizations(search).items(); }
    @DeLog(ot = LogOT.MODIFY, st = LogST.AI_SETTINGS)
    public void batch(OrgBatch batch) { manage.batch(batch); }
}
