package org.epst.services;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.epst.models.document_scolaire.documents.DocumentResultatImport;
import io.quarkus.runtime.Startup;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Startup
@ApplicationScoped
public class DocumentResultatImportWorker {
    private static final int LOT = 400;

    @Inject DocumentResultatImportStore store;
    @Inject DocumentResultatSpreadsheetReader reader;
    @Inject BibliothequeStorageService storage;

    private ExecutorService executor;

    @PostConstruct
    void demarrer() {
        executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "document-resultat-import");
            thread.setDaemon(true);
            return thread;
        });
        store.reprendreAuDemarrage().forEach(this::planifier);
    }

    public void planifier(Long id) {
        executor.submit(() -> traiter(id));
    }

    private void traiter(Long id) {
        String action = store.prendrePourImport(id);
        if ("IMPORT".equals(action)) {
            importer(id);
            return;
        }
        action = store.prendrePourIndexation(id);
        if ("INDEXATION".equals(action)) indexer(id);
    }

    private void importer(Long id) {
        Path fichier = null;
        try {
            DocumentResultatImport item = store.obtenir(id);
            if (item == null) return;
            String ext = extension(item.nomFichier);
            fichier = Files.createTempFile("document-resultat-", "." + ext);
            try (InputStream input = storage.openDocumentImport(id, item.objetS3)) {
                Files.copy(input, fichier, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }

            String empreinte = sha256(fichier);
            if (!store.enregistrerEmpreinte(id, empreinte)) return;
            List<DocumentResultatImportStore.Ligne> lot = new ArrayList<>(LOT);
            reader.lire(fichier, item.nomFichier, new DocumentResultatSpreadsheetReader.Consumer() {
                private boolean entetesEnregistrees;

                @Override
                public void entetes(List<String> entetes) {
                    if (entetesEnregistrees) return;
                    store.enregistrerEntetes(id, entetes);
                    entetesEnregistrees = true;
                }

                @Override
                public void ligne(int numeroLigne, java.util.Map<String, String> valeurs) {
                    lot.add(new DocumentResultatImportStore.Ligne(numeroLigne, valeurs));
                    if (lot.size() >= LOT) vider();
                }

                private void vider() {
                    if (lot.isEmpty()) return;
                    store.enregistrerLignes(id, List.copyOf(lot));
                    lot.clear();
                }
            });
            if (!lot.isEmpty()) store.enregistrerLignes(id, List.copyOf(lot));
            store.terminerImport(id);
        } catch (Exception error) {
            store.echouer(id, message(error));
        } finally {
            if (fichier != null) {
                try { Files.deleteIfExists(fichier); }
                catch (Exception ignored) { }
            }
        }
    }

    private void indexer(Long id) {
        try {
            long apresId = 0;
            while (true) {
                List<Long> ids = store.indexerLot(id, apresId);
                if (ids.isEmpty()) break;
                apresId = ids.get(ids.size() - 1);
            }
            store.terminerIndexation(id);
        } catch (Exception error) {
            store.echouer(id, message(error));
        }
    }

    private static String sha256(Path fichier) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = Files.newInputStream(fichier)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) >= 0) digest.update(buffer, 0, count);
        }
        return java.util.HexFormat.of().formatHex(digest.digest());
    }

    private static String extension(String fileName) {
        int point = fileName == null ? -1 : fileName.lastIndexOf('.');
        return point < 0 ? "data" : fileName.substring(point + 1).toLowerCase();
    }

    private static String message(Exception error) {
        String value = error.getMessage();
        if (value == null || value.isBlank()) value = error.getClass().getSimpleName();
        return value.length() > 1000 ? value.substring(0, 1000) : value;
    }

    @PreDestroy
    void arreter() {
        if (executor != null) executor.shutdownNow();
    }
}
