package org.epst.services;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.epst.models.document_scolaire.documents.Document;
import org.epst.models.document_scolaire.documents.DocumentResultatImport;
import org.epst.models.document_scolaire.documents.DocumentResultatImportLigne;
import org.epst.models.document_scolaire.documents.DocumentResultatValidation;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@ApplicationScoped
public class DocumentResultatService {
    private static final Map<String, Integer> POIDS = Map.of(
            "Identité", 65,
            "Date de naissance", 15,
            "Établissement", 10,
            "Année", 5,
            "Option", 5);

    @Inject ObjectMapper objectMapper;

    @Transactional
    public List<Map<String, Object>> candidats(Long documentId, Long importId) {
        Document document = Document.findById(documentId);
        DocumentResultatImport importation = DocumentResultatImport.findById(importId);
        if (document == null || importation == null || !"PRET".equals(importation.statut)) {
            return List.of();
        }
        if (!normaliser(document.documenrDemande).equals(normaliser(importation.typeDocument))) {
            return List.of();
        }
        if (!normaliser(document.annee).equals(normaliser(importation.anneeScolaire))) {
            return List.of();
        }

        String nom = normaliser(String.join(" ", safe(document.nom), safe(document.postnom), safe(document.prenom)));
        String date = document.dateNaissance == null ? "" : document.dateNaissance.toString();
        String ecole = normaliser(document.ecole);
        String annee = normaliser(document.annee);
        String option = normaliser(document.option);
        // Les recherches restent indexées même lorsque le fichier national
        // contient des millions de lignes : nom exact, date exacte, puis école.
        Map<Long, DocumentResultatImportLigne> candidates = new LinkedHashMap<>();
        String nomCanonique = nomCanonique(nom);
        if (!nomCanonique.isBlank()) {
            ajouterCandidats(candidates, DocumentResultatImportLigne.find(
                    "importation.id = ?1 and nomIndex = ?2", importId, nomCanonique)
                    .range(0, 199).list());
        }
        if (!date.isBlank()) {
            ajouterCandidats(candidates, DocumentResultatImportLigne.find(
                    "importation.id = ?1 and dateIndex = ?2", importId, date)
                    .range(0, 199).list());
        }
        if (!ecole.isBlank()) {
            io.quarkus.hibernate.orm.panache.PanacheQuery<DocumentResultatImportLigne> query;
            if (!annee.isBlank() && !option.isBlank()) {
                query = DocumentResultatImportLigne.find(
                        "importation.id = ?1 and ecoleIndex = ?2 and anneeIndex = ?3 "
                                + "and optionIndex = ?4", importId, ecole, annee, option);
            } else if (!annee.isBlank()) {
                query = DocumentResultatImportLigne.find(
                        "importation.id = ?1 and ecoleIndex = ?2 and anneeIndex = ?3",
                        importId, ecole, annee);
            } else if (!option.isBlank()) {
                query = DocumentResultatImportLigne.find(
                        "importation.id = ?1 and ecoleIndex = ?2 and optionIndex = ?3",
                        importId, ecole, option);
            } else {
                query = DocumentResultatImportLigne.find(
                        "importation.id = ?1 and ecoleIndex = ?2", importId, ecole);
            }
            ajouterCandidats(candidates, query.range(0, 99).list());
        }
        if (candidates.isEmpty()) return List.of();

        List<Map<String, Object>> ranked = new ArrayList<>();
        for (DocumentResultatImportLigne row : candidates.values()) {
            Map<String, String> raw = stringMap(readMap(row.valeursJson));
            Map<String, Object> mapping = readMap(importation.mappageJson);
            Map<String, String> identity = stringMap(mapping.get("identite"));
            String rowName = value(raw, identity, "nomComplet");
            if (blank(rowName)) {
                rowName = String.join(" ", value(raw, identity, "nom"),
                        value(raw, identity, "postnom"), value(raw, identity, "prenom"));
            }
            List<Map<String, Object>> comparison = comparer(
                    nom, date, ecole, annee, option,
                    normaliser(rowName), row.dateIndex, row.ecoleIndex,
                    row.anneeIndex, row.optionIndex);
            double score = score(comparison);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("id", row.id);
            result.put("numeroLigne", row.numeroLigne);
            result.put("score", score);
            result.put("comparaison", comparison);
            result.put("valeurs", raw);
            result.put("champsDocument", valeursDocument(raw, mapping));
            result.put("memeEcole", ecole.isBlank() || row.ecoleIndex == null
                    || row.ecoleIndex.isBlank() ? null : ecole.equals(row.ecoleIndex));
            ranked.add(result);
        }
        ranked.sort(Comparator.comparingDouble(
                item -> -((Number) item.get("score")).doubleValue()));
        return ranked.stream().limit(30).toList();
    }

    @Transactional
    public Map<String, Object> valider(Long documentId, Long importId, Long ligneId,
                                      String action, String acteur, String raison) {
        String actionNormalisee = "REFUSER".equalsIgnoreCase(action) ? "REFUSER" : "APPROUVER";
        if (!"APPROUVER".equalsIgnoreCase(action)
                && !"REFUSER".equalsIgnoreCase(action)) {
            throw new IllegalArgumentException("Action de validation inconnue.");
        }
        Document document = Document.findById(documentId);
        if (document == null) return null;
        if (document.valider == 1) {
            throw new IllegalStateException("Une demande déjà validée ne peut plus changer de résultat.");
        }
        List<Map<String, Object>> candidats = candidats(documentId, importId);
        Map<String, Object> selection = candidats.stream()
                .filter(row -> String.valueOf(row.get("id")).equals(String.valueOf(ligneId)))
                .findFirst().orElse(null);
        if (selection == null) {
            throw new IllegalArgumentException("La ligne choisie ne correspond pas à cette demande.");
        }
        DocumentResultatValidation decision = new DocumentResultatValidation();
        decision.documentId = documentId;
        decision.importId = importId;
        decision.ligneId = ligneId;
        decision.scoreEgalite = ((Number) selection.get("score")).doubleValue();
        decision.comparaisonJson = json(selection.get("comparaison"));
        decision.action = actionNormalisee;
        decision.acteur = acteur;
        decision.raison = raison;
        decision.creeLe = LocalDateTime.now();
        decision.persist();
        return validationMap(decision, selection);
    }

    @Transactional
    public Map<String, Object> validationCourante(Long documentId) {
        DocumentResultatValidation validation = DocumentResultatValidation.<DocumentResultatValidation>find(
                        "documentId = ?1 order by creeLe desc, id desc", documentId)
                .firstResult();
        if (validation == null) return null;
        DocumentResultatImportLigne row = DocumentResultatImportLigne.findById(validation.ligneId);
        DocumentResultatImport importation = DocumentResultatImport.findById(validation.importId);
        Map<String, Object> selection = row == null || importation == null
                ? Map.of() : ligneMap(row, importation);
        return validationMap(validation, selection);
    }

    @Transactional
    public void chargerDansDocument(Document document) {
        DocumentResultatValidation validation = DocumentResultatValidation.<DocumentResultatValidation>find(
                        "documentId = ?1 order by creeLe desc, id desc", document.id)
                .firstResult();
        if (validation == null || !"APPROUVER".equals(validation.action)) return;
        DocumentResultatImportLigne row = DocumentResultatImportLigne.findById(validation.ligneId);
        DocumentResultatImport importation = DocumentResultatImport.findById(validation.importId);
        if (row == null || importation == null) return;
        Map<String, String> values = stringMap(readMap(row.valeursJson));
        Map<String, Object> mapping = readMap(importation.mappageJson);
        Map<String, String> identity = stringMap(mapping.get("identite"));
        Map<String, String> printable = stringMap(mapping.get("champsDocument"));
        Map<String, String> rendered = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : printable.entrySet()) {
            String value = values.get(entry.getValue());
            if (value != null && !value.isBlank()) rendered.put(entry.getKey(), value);
        }
        String percentage = value(values, identity, "pourcentage");
        String mention = value(values, identity, "mention");
        for (Map.Entry<String, String> entry : rendered.entrySet()) {
            String label = normaliser(entry.getKey());
            if (percentage.isBlank() && (label.contains("pourcentage") || label.equals("total"))) {
                percentage = entry.getValue();
            }
            if (mention.isBlank() && label.contains("mention")) mention = entry.getValue();
        }
        if (!percentage.isBlank()) rendered.put("Pourcentage", percentage);
        if (!mention.isBlank()) rendered.put("Mention", mention);
        document.resultatChamps = rendered;
        document.resultatPourcentage = percentage;
        document.resultatMention = mention;
    }

    @Transactional
    public boolean aValidationApprouvee(Long documentId) {
        DocumentResultatValidation validation = DocumentResultatValidation.<DocumentResultatValidation>find(
                        "documentId = ?1 order by creeLe desc, id desc", documentId)
                .firstResult();
        return validation != null && "APPROUVER".equals(validation.action);
    }

    public boolean requiertResultat(String typeDocument) {
        String type = normaliser(typeDocument);
        return type.contains("reussite")
                || type.contains("equivalence")
                || type.contains("non delivrance")
                || type.contains("a qui de droit")
                || type.contains("performance")
                || (type.contains("releve") && (type.contains("cote") || type.contains("note")))
                || type.contains("note d acquis")
                || type.contains("bulletin scolaire")
                || type.contains("certificat d etude primaire")
                || type.contains("diplome d etat")
                || type.contains("brevet professionnel");
    }

    private Map<String, Object> ligneMap(DocumentResultatImportLigne row,
                                         DocumentResultatImport importation) {
        Map<String, Object> result = new LinkedHashMap<>();
        Map<String, String> raw = stringMap(readMap(row.valeursJson));
        Map<String, Object> mapping = readMap(importation.mappageJson);
        result.put("id", row.id);
        result.put("numeroLigne", row.numeroLigne);
        result.put("valeurs", raw);
        result.put("champsDocument", valeursDocument(raw, mapping));
        return result;
    }

    private Map<String, String> valeursDocument(Map<String, String> raw, Map<String, Object> mapping) {
        Map<String, String> source = stringMap(mapping.get("champsDocument"));
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : source.entrySet()) {
            String value = raw.get(entry.getValue());
            if (value != null && !value.isBlank()) result.put(entry.getKey(), value);
        }
        Map<String, String> identity = stringMap(mapping.get("identite"));
        for (String key : List.of("pourcentage", "mention")) {
            String value = value(raw, identity, key);
            if (!value.isBlank()) result.put(key.equals("pourcentage") ? "Pourcentage" : "Mention", value);
        }
        return result;
    }

    private Map<String, Object> validationMap(DocumentResultatValidation item,
                                              Map<String, Object> selection) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", item.id);
        result.put("documentId", item.documentId);
        result.put("importId", item.importId);
        result.put("ligneId", item.ligneId);
        result.put("score", item.scoreEgalite);
        result.put("comparaison", readList(item.comparaisonJson));
        result.put("action", item.action);
        result.put("acteur", item.acteur);
        result.put("raison", item.raison);
        result.put("creeLe", item.creeLe);
        result.put("selection", selection);
        return result;
    }

    private List<Map<String, Object>> comparer(String nom, String date, String ecole,
            String annee, String option, String rowName, String rowDate,
            String rowSchool, String rowYear, String rowOption) {
        List<Map<String, Object>> fields = new ArrayList<>();
        ajouter(fields, "Identité", nom, rowName, similarite(nom, rowName));
        ajouter(fields, "Date de naissance", date, rowDate,
                date.isBlank() || rowDate == null || rowDate.isBlank()
                        ? null : (date.equals(rowDate) ? 100 : 0));
        ajouter(fields, "Établissement", ecole, rowSchool,
                similarite(ecole, rowSchool));
        ajouter(fields, "Année", annee, rowYear,
                similarite(annee, rowYear));
        ajouter(fields, "Option", option, rowOption,
                similarite(option, rowOption));
        return fields;
    }

    private static void ajouter(List<Map<String, Object>> fields, String label,
                                String requested, String found, Integer equality) {
        if (requested == null || requested.isBlank() || found == null || found.isBlank()
                || equality == null) return;
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("champ", label);
        item.put("demande", requested);
        item.put("fichier", found);
        item.put("egalite", equality);
        item.put("poids", POIDS.getOrDefault(label, 0));
        fields.add(item);
    }

    private static double score(List<Map<String, Object>> fields) {
        int poids = fields.stream().mapToInt(item -> ((Number) item.get("poids")).intValue()).sum();
        if (poids == 0) return 0;
        double total = 0;
        for (Map<String, Object> field : fields) {
            total += ((Number) field.get("egalite")).doubleValue()
                    * ((Number) field.get("poids")).intValue();
        }
        return Math.round(total / poids * 10.0) / 10.0;
    }

    private static Integer similarite(String left, String right) {
        if (left == null || right == null || left.isBlank() || right.isBlank()) return null;
        String a = normaliser(left);
        String b = normaliser(right);
        if (a.equals(b)) return 100;
        // Les colonnes nom/postnom/prénom ne sont pas toujours dans le même ordre.
        String aTokens = java.util.Arrays.stream(a.split(" ")).sorted().reduce("", (x, y) -> x + " " + y).trim();
        String bTokens = java.util.Arrays.stream(b.split(" ")).sorted().reduce("", (x, y) -> x + " " + y).trim();
        if (aTokens.equals(bTokens)) return 100;
        int distance = levenshtein(aTokens, bTokens);
        return Math.max(0, 100 - (int) Math.round(100.0 * distance
                / Math.max(aTokens.length(), bTokens.length())));
    }

    private static int levenshtein(String a, String b) {
        int[] previous = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) previous[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int[] current = new int[b.length() + 1];
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            previous = current;
        }
        return previous[b.length()];
    }

    private Map<String, Object> readMap(String json) {
        if (blank(json)) return Map.of();
        try { return objectMapper.readValue(json, new TypeReference<>() {}); }
        catch (Exception ignored) { return Map.of(); }
    }

    private List<Map<String, Object>> readList(String json) {
        if (blank(json)) return List.of();
        try { return objectMapper.readValue(json, new TypeReference<>() {}); }
        catch (Exception ignored) { return List.of(); }
    }

    private String json(Object value) {
        try { return objectMapper.writeValueAsString(value); }
        catch (Exception error) { throw new IllegalStateException("JSON indisponible", error); }
    }

    private static Map<String, String> stringMap(Object value) {
        Map<String, String> result = new LinkedHashMap<>();
        if (value instanceof Map<?, ?> map) map.forEach((key, item) -> {
            if (key != null && item != null) result.put(key.toString(), item.toString());
        });
        return result;
    }

    private static String value(Map<String, String> values, Map<String, String> mapping, String key) {
        String column = mapping.get(key);
        return column == null ? "" : values.getOrDefault(column, "");
    }

    private static String normaliser(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ").trim().replaceAll("\\s+", " ");
    }

    private static String nomCanonique(String value) {
        return java.util.Arrays.stream(normaliser(value).split(" "))
                .filter(token -> !token.isBlank())
                .sorted()
                .collect(java.util.stream.Collectors.joining(" "));
    }

    private static void ajouterCandidats(
            Map<Long, DocumentResultatImportLigne> destination,
            List<DocumentResultatImportLigne> rows) {
        for (DocumentResultatImportLigne row : rows) destination.putIfAbsent(row.id, row);
    }

    private static String safe(String value) { return value == null ? "" : value; }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
}
