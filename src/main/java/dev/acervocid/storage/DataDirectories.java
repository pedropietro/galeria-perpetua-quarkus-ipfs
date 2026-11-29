package dev.acervocid.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jboss.logging.Logger;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class DataDirectories {

    private static final Logger LOG = Logger.getLogger(DataDirectories.class);

    @Inject
    @ConfigProperty(name = "quarkus.datasource.jdbc.url")
    String jdbcUrl;

    @Inject
    @ConfigProperty(name = "quarkus.ipfs.storage-path")
    String storagePath;

    void onStart(@Observes StartupEvent event) {
        try {
            Files.createDirectories(Path.of(storagePath));
            createH2Parent();
        } catch (IOException failure) {
            LOG.warnf(failure, "Não foi possível criar os diretórios de dados.");
        }
    }

    private void createH2Parent() throws IOException {
        String prefix = "jdbc:h2:file:";
        if (!jdbcUrl.startsWith(prefix)) {
            return;
        }
        String path = jdbcUrl.substring(prefix.length());
        int separator = path.indexOf(';');
        if (separator >= 0) {
            path = path.substring(0, separator);
        }
        Path file = Path.of(path);
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
    }
}
