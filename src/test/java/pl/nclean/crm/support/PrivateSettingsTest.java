package pl.nclean.crm.support;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/** The server reads /etc/nclean-crm/secrets.properties. A name that means nothing there would be skipped in silence. */
class PrivateSettingsTest {
    @TempDir Path folder;

    @ParameterizedTest
    @ValueSource(strings={
        "CRM_ONLINE_PUBLIC=true\nCRM_CMS_ENABLED=true\nCRM_CONTACT_ENABLED=true\nCRM_CONTACT_URL=jdbc:postgresql://127.0.0.1/strona\nCRM_CONTACT_USERNAME=czyta\nCRM_CONTACT_PASSWORD=x",
        "crm.online.public=true\ncrm.cms.enabled=true\ncrm.contact.enabled=true\ncrm.contact.url=jdbc:postgresql://127.0.0.1/strona\ncrm.contact.username=czyta\ncrm.contact.password=x"})
    void bothNamesWorkInTheFile(String content) throws Exception {
        var env=settings(content);
        for(var name:new String[]{"crm.online.public","crm.cms.enabled","crm.contact.enabled"}) assertEquals("true",env.getProperty(name),name);
        assertEquals("jdbc:postgresql://127.0.0.1/strona",env.getProperty("crm.contact.url"));
        assertEquals("czyta",env.getProperty("crm.contact.username"));
        assertEquals("x",env.getProperty("crm.contact.password"));
    }

    @Test void connectionsWithTheWebsiteStayOffWithoutSettings() throws Exception {
        var env=settings("");
        for(var name:new String[]{"crm.online.public","crm.cms.enabled","crm.contact.enabled"}) assertEquals("false",env.getProperty(name),name);
        var missing=assertThrows(IllegalArgumentException.class,()->env.resolveRequiredPlaceholders("${crm.contact.url}"));
        assertTrue(missing.getMessage().contains("CRM_CONTACT_URL"),missing.getMessage());
    }

    private StandardEnvironment settings(String content) throws Exception {
        var file=Files.writeString(folder.resolve("secrets.properties"),content);
        var env=new StandardEnvironment();
        // As in deploy/nclean-crm.service.example, without variables of the computer that runs the test.
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        env.getPropertySources().addFirst(new MapPropertySource("commandLineArgs",Map.of("spring.config.import",file.toUri().toString())));
        ConfigDataEnvironmentPostProcessor.applyTo(env);
        return env;
    }
}
