package org.epst.services;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.epst.models.document_scolaire.documents.DocumentResultatImport;
import org.epst.models.document_scolaire.documents.DocumentResultatImportLigne;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@ApplicationScoped
public class DocumentResultatImportStore {
    private static final int TAILLE_LOT = 400;

    @Inject EntityManager entityManager;
    @Inject ObjectMapper objectMapper;

    @Transactional
    public DocumentResultatImport creer(String typeDocument, String annee,
                                        String nomFichier, String contentType,
                                        String acteur, String empreinteSha256) {
        DocumentResultatImport item = new DocumentResultatImport();
        item.typeDocument = typeDocument;
        item.anneeScolaire = annee;
        item.nomFichier = nomFichier;
        item.contentType = contentType;
        item.objetS3 = "pending";
        item.importePar = acteur;
        item.empreinteSha256 = blank(empreinteSha256)
                ? null : empreinteSha256.trim().toLowerCase(Locale.ROOT);
        item.statut = "UPLOAD";
        item.persist();
        return item;
    }

    @Transactional
    public DocumentResultatImport trouverDoublonEmpreinte(
            String typeDocument, String anneeScolaire, String empreinte) {
        return trouverDoublonEmpreinte(
                typeDocument, anneeScolaire, empreinte, null);
    }

    private DocumentResultatImport trouverDoublonEmpreinte(
            String typeDocument, String anneeScolaire,
            String empreinte, Long idExclu) {
        if (blank(empreinte)) return null;
        String hash = empreinte.trim().toLowerCase(Locale.ROOT);
        LocalDateTime seuilUpload = LocalDateTime.now().minusMinutes(30);
        String requete = "typeDocument = ?1 and anneeScolaire = ?2 "
                + "and empreinteSha256 = ?3 and ("
                + "statut in ('A_TRAITER','TRAITEMENT','A_MAPPER','INDEXATION','PRET') "
                + "or (statut = 'UPLOAD' and modifieLe > ?4))";
        if (idExclu == null) {
            return DocumentResultatImport.<DocumentResultatImport>find(
                    requete + " order by id",
                    typeDocument, anneeScolaire, hash, seuilUpload)
                    .firstResult();
        }
        return DocumentResultatImport.<DocumentResultatImport>find(
                requete + " and id <> ?5 order by id",
                typeDocument, anneeScolaire, hash, seuilUpload, idExclu)
                .firstResult();
    }

    @Transactional
    public void definirObjet(Long id, String key) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null) return;
        item.objetS3 = key;
        item.modifieLe = LocalDateTime.now();
    }

    @Transactional
    public boolean mettreEnAttente(Long id) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null || !"UPLOAD".equals(item.statut)) return false;
        item.statut = "A_TRAITER";
        item.erreur = null;
        item.modifieLe = LocalDateTime.now();
        return true;
    }

    @Transactional
    public boolean relancer(Long id) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null || !("ERREUR".equals(item.statut)
                || "DOUBLON".equals(item.statut))) return false;
        if ("DOUBLON".equals(item.statut)) return false;
        item.statut = "A_TRAITER";
        item.erreur = null;
        item.modifieLe = LocalDateTime.now();
        return true;
    }

    @Transactional
    public DocumentResultatImport obtenir(Long id) {
        return DocumentResultatImport.findById(id);
    }

    @Transactional
    public List<Map<String, Object>> lister(String typeDocument, String annee) {
        List<DocumentResultatImport> imports;
        if (blank(typeDocument) && blank(annee)) {
            imports = DocumentResultatImport.list("order by creeLe desc");
        } else if (blank(typeDocument)) {
            imports = DocumentResultatImport.list("anneeScolaire = ?1 order by creeLe desc", annee);
        } else if (blank(annee)) {
            imports = DocumentResultatImport.list("typeDocument = ?1 order by creeLe desc", typeDocument);
        } else {
            imports = DocumentResultatImport.list(
                    "typeDocument = ?1 and anneeScolaire = ?2 order by creeLe desc",
                    typeDocument, annee);
        }
        return imports.stream().map(this::mapImport).toList();
    }

    @Transactional
    public Map<String, Object> details(Long id) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null) return null;
        Map<String, Object> result = mapImport(item);
        result.put("entetes", lireListe(item.entetesJson));
        result.put("apercu", lireListeMaps(item.apercuJson));
        return result;
    }

    @Transactional
    public String prendrePourImport(Long id) {
        int pris = DocumentResultatImport.update(
                "statut = ?1, erreur = null, modifieLe = ?2 where id = ?3 and statut = ?4",
                "TRAITEMENT", LocalDateTime.now(), id, "A_TRAITER");
        if (pris == 0) return null;
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null) return null;
        DocumentResultatImportLigne.delete("importation.id", id);
        item.nombreLignes = 0;
        item.entetesJson = null;
        item.apercuJson = null;
        return "IMPORT";
    }

    @Transactional
    public String prendrePourIndexation(Long id) {
        int pris = DocumentResultatImport.update(
                "statut = ?1, erreur = null, modifieLe = ?2 where id = ?3 and statut = ?4",
                "TRAITEMENT", LocalDateTime.now(), id, "INDEXATION");
        return pris == 0 ? null : "INDEXATION";
    }

    @Transactional
    public List<Long> reprendreAuDemarrage() {
        // Aucune tâche ne tourne encore au moment de @Startup : reprendre aussi
        // les imports interrompus depuis moins de dix minutes.
        List<DocumentResultatImport> interrompus = DocumentResultatImport.list(
                "statut = ?1", "TRAITEMENT");
        for (DocumentResultatImport item : interrompus) {
            item.statut = blank(item.mappageJson) ? "A_TRAITER" : "INDEXATION";
            item.modifieLe = LocalDateTime.now();
        }
        return DocumentResultatImport.<DocumentResultatImport>list(
                        "statut = 'A_TRAITER' or statut = 'INDEXATION'").stream()
                .map(item -> item.id)
                .toList();
    }

    @Transactional
    public void commencer(Long id) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item != null) {
            // Une reprise supprime les lignes partielles avant de reparcourir le fichier.
            if ("A_TRAITER".equals(item.statut)) {
                DocumentResultatImportLigne.delete("importation.id", id);
                item.nombreLignes = 0;
                item.entetesJson = null;
                item.apercuJson = null;
                item.empreinteSha256 = null;
            }
            item.statut = "TRAITEMENT";
            item.erreur = null;
            item.modifieLe = LocalDateTime.now();
        }
    }

    @Transactional
    public boolean marquerEnTraitement(Long id) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null || !("A_TRAITER".equals(item.statut)
                || "INDEXATION".equals(item.statut))) return false;
        item.statut = "TRAITEMENT";
        item.erreur = null;
        item.modifieLe = LocalDateTime.now();
        return true;
    }

    @Transactional
    public void enregistrerEntetes(Long id, List<String> headers) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null) throw new IllegalArgumentException("Import introuvable.");
        item.entetesJson = json(headers);
        item.apercuJson = json(new ArrayList<Map<String, Object>>());
        item.modifieLe = LocalDateTime.now();
    }

    @Transactional
    public void enregistrerLignes(Long importId, List<Ligne> lignes) {
        if (lignes.isEmpty()) return;
        DocumentResultatImport item = DocumentResultatImport.findById(importId);
        if (item == null) throw new IllegalArgumentException("Import introuvable.");
        List<Map<String, Object>> preview = lireListeMaps(item.apercuJson);
        for (Ligne source : lignes) {
            DocumentResultatImportLigne row = new DocumentResultatImportLigne();
            row.importation = item;
            row.numeroLigne = source.numeroLigne();
            row.valeursJson = json(source.valeurs());
            entityManager.persist(row);
            if (preview.size() < 12) {
                preview.add(Map.of("numeroLigne", source.numeroLigne(),
                        "valeurs", source.valeurs()));
            }
        }
        item.nombreLignes += lignes.size();
        item.apercuJson = json(preview);
        item.modifieLe = LocalDateTime.now();
        entityManager.flush();
        entityManager.clear();
    }

    @Transactional
    public boolean enregistrerEmpreinte(Long id, String hash) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null) return false;
        String empreinte = blank(hash) ? null : hash.trim().toLowerCase(Locale.ROOT);
        DocumentResultatImport doublon = trouverDoublonEmpreinte(
                item.typeDocument, item.anneeScolaire, empreinte, id);
        if (doublon != null) {
            item.statut = "DOUBLON";
            item.erreur = "Ce fichier a déjà été déployé (import #"
                    + doublon.id + " : " + safe(doublon.nomFichier)
                    + " — " + safe(doublon.typeDocument)
                    + " / " + safe(doublon.anneeScolaire) + ").";
            item.empreinteSha256 = empreinte;
            item.modifieLe = LocalDateTime.now();
            return false;
        }
        item.empreinteSha256 = empreinte;
        item.modifieLe = LocalDateTime.now();
        return true;
    }

    @Transactional
    public void terminerImport(Long id) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null) return;
        item.statut = item.nombreLignes == 0 ? "ERREUR" : "A_MAPPER";
        item.erreur = item.nombreLignes == 0 ? "Aucune ligne de données n'a été trouvée." : null;
        item.modifieLe = LocalDateTime.now();
    }

    @Transactional
    public boolean enregistrerMappage(Long id, Map<String, Object> mapping) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null || !"A_MAPPER".equals(item.statut)) return false;
        item.mappageJson = json(mapping == null ? Map.of() : mapping);
        item.statut = "INDEXATION";
        item.erreur = null;
        item.modifieLe = LocalDateTime.now();
        return true;
    }

    @Transactional
    public List<Long> lignesAIndexer(Long importId, Long apresId) {
        return DocumentResultatImportLigne.<DocumentResultatImportLigne>find(
                        "importation.id = ?1 and id > ?2 order by id", importId,
                        apresId == null ? 0L : apresId)
                .range(0, TAILLE_LOT - 1)
                .list().stream().map(row -> row.id).toList();
    }

    @Transactional
    public List<Long> indexerLot(Long importId, Long apresId) {
        DocumentResultatImport item = DocumentResultatImport.findById(importId);
        if (item == null) return List.of();
        List<DocumentResultatImportLigne> rows = DocumentResultatImportLigne.<DocumentResultatImportLigne>find(
                        "importation.id = ?1 and id > ?2 order by id", importId,
                        apresId == null ? 0L : apresId)
                .range(0, TAILLE_LOT - 1)
                .list();
        if (rows.isEmpty()) return List.of();
        Map<String, Object> mapping = readMap(item.mappageJson);
        Map<String, String> identity = readStringMap(mapping.get("identite"));
        for (DocumentResultatImportLigne row : rows) {
            Map<String, String> raw = readStringMap(readMap(row.valeursJson));
            String fullName = value(raw, identity, "nomComplet");
            if (blank(fullName)) {
                fullName = String.join(" ", List.of(
                        value(raw, identity, "nom"),
                        value(raw, identity, "postnom"),
                        value(raw, identity, "prenom")));
            }
            row.nomIndex = nomCanonique(fullName);
            row.dateIndex = dateCanonique(value(raw, identity, "dateNaissance"));
            row.ecoleIndex = normaliser(value(raw, identity, "ecole"));
            row.anneeIndex = normaliser(value(raw, identity, "annee"));
            row.optionIndex = normaliser(value(raw, identity, "option"));
            row.referenceIndex = normaliser(value(raw, identity, "reference"));
        }
        item.modifieLe = LocalDateTime.now();
        entityManager.flush();
        List<Long> ids = rows.stream().map(row -> row.id).toList();
        entityManager.clear();
        return ids;
    }

    @Transactional
    public void terminerIndexation(Long id) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null) return;
        item.statut = "PRET";
        item.modifieLe = LocalDateTime.now();
        item.erreur = null;
    }

    @Transactional
    public void echouer(Long id, String message) {
        DocumentResultatImport item = DocumentResultatImport.findById(id);
        if (item == null) return;
        item.statut = "ERREUR";
        item.erreur = message == null ? "Traitement du fichier impossible." : message;
        item.modifieLe = LocalDateTime.now();
    }

    private Map<String, Object> mapImport(DocumentResultatImport item) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", item.id);
        result.put("typeDocument", item.typeDocument);
        result.put("anneeScolaire", item.anneeScolaire);
        result.put("nomFichier", item.nomFichier);
        result.put("statut", item.statut);
        result.put("nombreLignes", item.nombreLignes);
        result.put("empreinteSha256", item.empreinteSha256);
        result.put("erreur", item.erreur);
        result.put("creeLe", item.creeLe);
        result.put("mappage", readMap(item.mappageJson));
        return result;
    }

    private static String value(Map<String, String> raw, Map<String, String> mapping, String key) {
        String column = mapping.get(key);
        return column == null ? "" : raw.getOrDefault(column, "");
    }

    private Map<String, Object> readMap(String value) {
        if (blank(value)) return new LinkedHashMap<>();
        try { return objectMapper.readValue(value, new TypeReference<>() {}); }
        catch (Exception ignored) { return new LinkedHashMap<>(); }
    }

    private Map<String, String> readStringMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, String> result = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                if (key != null && item != null) result.put(key.toString(), item.toString());
            });
            return result;
        }
        return new LinkedHashMap<>();
    }

    private List<String> lireListe(String value) {
        if (blank(value)) return new ArrayList<>();
        try { return objectMapper.readValue(value, new TypeReference<>() {}); }
        catch (Exception ignored) { return new ArrayList<>(); }
    }

    private List<Map<String, Object>> lireListeMaps(String value) {
        if (blank(value)) return new ArrayList<>();
        try { return objectMapper.readValue(value, new TypeReference<>() {}); }
        catch (Exception ignored) { return new ArrayList<>(); }
    }

    private String json(Object value) {
        try { return objectMapper.writeValueAsString(value); }
        catch (Exception error) { throw new IllegalStateException("JSON indisponible", error); }
    }

    private static String normaliser(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim().replaceAll("\\s+", " ");
    }

    private static String nomCanonique(String value) {
        return java.util.Arrays.stream(normaliser(value).split(" "))
                .filter(token -> !token.isBlank())
                .sorted()
                .collect(java.util.stream.Collectors.joining(" "));
    }

    private static String dateCanonique(String value) {
        if (blank(value)) return "";
        String raw = value.trim();
        for (java.time.format.DateTimeFormatter formatter : List.of(
                java.time.format.DateTimeFormatter.ISO_LOCAL_DATE,
                java.time.format.DateTimeFormatter.ofPattern("d/M/uuuu"),
                java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu"),
                java.time.format.DateTimeFormatter.ofPattern("d/M/uu"),
                java.time.format.DateTimeFormatter.ofPattern("dd/MM/uu"),
                java.time.format.DateTimeFormatter.ofPattern("d-M-uuuu"),
                java.time.format.DateTimeFormatter.ofPattern("dd-MM-uuuu"),
                java.time.format.DateTimeFormatter.ofPattern("d-M-uu"),
                java.time.format.DateTimeFormatter.ofPattern("dd-MM-uu"),
                java.time.format.DateTimeFormatter.ofPattern("d.M.uuuu"),
                java.time.format.DateTimeFormatter.ofPattern("dd.MM.uuuu"),
                java.time.format.DateTimeFormatter.ofPattern("d.M.uu"),
                java.time.format.DateTimeFormatter.ofPattern("dd.MM.uu"))) {
            try {
                return java.time.LocalDate.parse(raw, formatter).toString();
            } catch (java.time.format.DateTimeParseException ignored) {
                // Essayer les formats courants des exports scolaires.
            }
        }
        return normaliser(raw);
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static String safe(String value) { return value == null ? "" : value.trim(); }

    public record Ligne(int numeroLigne, Map<String, String> valeurs) {}
}
