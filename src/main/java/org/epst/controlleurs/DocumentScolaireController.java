package org.epst.controlleurs;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.epst.models.document_scolaire.documents.Document;
import org.epst.models.document_scolaire.documents.DocumentHistorique;
import org.epst.models.document_scolaire.documents.DocumentMetier;
import org.epst.models.document_scolaire.documents.TarifDocument;
import org.epst.services.DocumentTemplateService;
import org.epst.services.DocumentResultatService;

import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

@Path("documentscolaire")
public class DocumentScolaireController {

    @Inject
    DocumentMetier documentMetier;

    @Inject
    DocumentTemplateService templateService;

    @Inject
    DocumentResultatService resultatService;

    @ConfigProperty(
            name = "app.public.base-url",
            defaultValue = "https://educ-app-serveur-43d00822f87c.herokuapp.com")
    String publicBaseUrl;

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private String baseUrl() {
        String base = publicBaseUrl == null ? "" : publicBaseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    private static boolean estDemandeAssistee(String demandeurType) {
        return normaliserPourTri(demandeurType).contains("assist");
    }

    private static String mediaTypePourProcuration(String ext) {
        String valeur = normaliserPourTri(ext);
        if (valeur.contains("pdf")) return "application/pdf";
        if (valeur.contains("png")) return "image/png";
        if (valeur.contains("jpg") || valeur.contains("jpeg")) return "image/jpeg";
        if (valeur.contains("webp")) return "image/webp";
        if (valeur.contains("gif")) return "image/gif";
        return MediaType.APPLICATION_OCTET_STREAM;
    }

    private String ensurePublicToken(Document document) {
        if (document.publicToken == null || document.publicToken.trim().isEmpty()) {
            document.publicToken = java.util.UUID.randomUUID()
                    .toString().replace("-", "");
        }
        return document.publicToken;
    }

    private String publicUrl(Document document) {
        return baseUrl() + "/documentscolaire/public/" + ensurePublicToken(document);
    }

    private String qrCodeUrl(Document document) {
        return baseUrl() + "/documentscolaire/qrcode/" + ensurePublicToken(document);
    }

    private byte[] chargerRessource(String chemin) {
        try (java.io.InputStream is = Thread.currentThread()
                .getContextClassLoader().getResourceAsStream(chemin)) {
            return is == null ? null : is.readAllBytes();
        } catch (IOException ignored) {
            return null;
        }
    }

    private String ensureNumeroDocument(Document document) {
        if (document.numeroDocument == null || document.numeroDocument.trim().isEmpty()) {
            String annee = String.valueOf(java.time.LocalDate.now().getYear());
            document.numeroDocument =
                    "MINEDU-NC/IGE/8000/" + document.id + "/" + annee;
        }
        return document.numeroDocument;
    }

    private String maintenant() {
        return LocalDateTime.now().format(DATE_FORMAT);
    }

    private static String texte(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    private static String normaliserPourTri(String valeur) {
        if (valeur == null) return "";
        return java.text.Normalizer.normalize(valeur, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase();
    }

    private static int entier(Object value, int fallback) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value != null) {
            try {
                return Integer.parseInt(value.toString().trim());
            } catch (Exception ignored) {
            }
        }
        return fallback;
    }

    private String actionPourStatut(int statut) {
        switch (statut) {
            case 1:
                return "Validée";
            case 2:
                return "Refusée";
            case 3:
                return "Expirée";
            default:
                return "En attente";
        }
    }

    private void ajouterHistorique(Long documentId, String action, int statut,
                                   Integer ancienStatut, String raison,
                                   String auteur, String auteurMatricule) {
        DocumentHistorique historique = new DocumentHistorique();
        historique.documentId = documentId;
        historique.action = action;
        historique.statut = statut;
        historique.ancienStatut = ancienStatut;
        historique.raison = raison;
        historique.auteur = auteur;
        historique.auteurMatricule = auteurMatricule;
        historique.date = maintenant();
        historique.persist();
    }

    private HashMap<String, Object> documentMap(Document document) {
        HashMap<String, Object> doc = new HashMap<>();
        doc.put("id", document.id);
        doc.put("nom", document.nom);
        doc.put("postnom", document.postnom);
        doc.put("prenom", document.prenom);
        doc.put("sexe", document.sexe);
        doc.put("lieuNaissance", document.lieuNaissance);
        doc.put("dateNaissance", document.dateNaissance == null ? null : document.dateNaissance.toString());
        doc.put("telephone", document.telephone);
        doc.put("nompere", document.nompere);
        doc.put("nommere", document.nommere);
        doc.put("adresse", document.adresse);
        doc.put("provinceOrigine", document.provinceOrigine);
        doc.put("ext1", document.ext1);
        doc.put("ecole", document.ecole);
        doc.put("provinceEcole", document.provinceEcole);
        doc.put("provinceEducationnel", document.provinceEducationnel);
        doc.put("option", document.option);
        doc.put("annee", document.annee);
        doc.put("datedemande", document.datedemande);
        doc.put("documenrDemande", document.documenrDemande);
        doc.put("documenrDemandecode", document.documenrDemandecode);
        doc.put("matricule", document.matricule);
        doc.put("reference", document.reference);
        doc.put("raison", document.raison);
        doc.put("type", document.type);
        doc.put("valider", document.valider);
        doc.put("validerPar", document.validerPar);
        doc.put("validerParMatricule", document.validerParMatricule);
        doc.put("dateValidation", document.dateValidation);
        doc.put("hasPhoto", document.photo != null && document.photo.length > 0);
        doc.put("publicToken", ensurePublicToken(document));
        doc.put("publicUrl", publicUrl(document));
        doc.put("qrCodeUrl", qrCodeUrl(document));
        doc.put("numeroDocument", ensureNumeroDocument(document));
        doc.put("demandeurType", document.demandeurType);
        doc.put("assistantNom", document.assistantNom);
        doc.put("assistantPostnom", document.assistantPostnom);
        doc.put("assistantPrenom", document.assistantPrenom);
        doc.put("assistantTelephone", document.assistantTelephone);
        doc.put("assistantAffinite", document.assistantAffinite);
        boolean hasProcuration = document.procuration != null && document.procuration.length > 0;
        doc.put("hasProcuration", hasProcuration);
        doc.put("procurationExt", document.procurationExt);
        doc.put("procurationNom", document.procurationNom);
        doc.put("procurationUrl", hasProcuration
                ? baseUrl() + "/documentscolaire/procuration/" + document.id
                : null);
        boolean resultatRequis = resultatService.requiertResultat(document.documenrDemande);
        doc.put("resultatRequis", resultatRequis);
        doc.put("resultatValide",
                resultatRequis && resultatService.aValidationApprouvee(document.id));
        return doc;
    }

    private void enrichirResultat(Document document, Map<String, Object> doc) {
        if (!Boolean.TRUE.equals(doc.get("resultatValide"))) return;
        resultatService.chargerDansDocument(document);
        doc.put("resultatPourcentage", document.resultatPourcentage);
        doc.put("resultatMention", document.resultatMention);
        doc.put("resultatChamps", document.resultatChamps);
    }

    private List<HashMap<String, Object>> historiqueList(Long documentId) {
        List<DocumentHistorique> items = DocumentHistorique.list("documentId", documentId);
        items.sort(Comparator.comparing(h -> h.id == null ? 0L : h.id));
        List<HashMap<String, Object>> result = new ArrayList<>();
        for (DocumentHistorique item : items) {
            HashMap<String, Object> map = new HashMap<>();
            map.put("id", item.id);
            map.put("documentId", item.documentId);
            map.put("action", item.action);
            map.put("statut", item.statut);
            map.put("ancienStatut", item.ancienStatut);
            map.put("raison", item.raison);
            map.put("auteur", item.auteur);
            map.put("auteurMatricule", item.auteurMatricule);
            map.put("date", item.date);
            result.add(map);
        }
        return result;
    }

    @Path("enregistrement")
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.TEXT_PLAIN)
    @Transactional
    public Response saveDemande(Document d) throws IOException {
        if (estDemandeAssistee(d.demandeurType)
                && (d.procuration == null || d.procuration.length == 0)) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(Map.of(
                            "error",
                            "Une procuration (photo ou PDF) est obligatoire pour une "
                                    + "demande déposée par un tiers."))
                    .build();
        }
        if (d.publicToken == null || d.publicToken.trim().isEmpty()) {
            d.publicToken = java.util.UUID.randomUUID().toString().replace("-", "");
        }
        d.persist();
        ensureNumeroDocument(d);

        String demandeur = ((d.nom == null ? "" : d.nom) + " "
                + (d.postnom == null ? "" : d.postnom) + " "
                + (d.prenom == null ? "" : d.prenom)).trim();
        ajouterHistorique(d.id, "Demande soumise", d.valider, null, null,
                demandeur, d.matricule);

        return Response.status(Response.Status.CREATED).entity(d).build();
    }

    @Path("all/demandeencour")
    @GET
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Response getAllDemandeEnCour(@QueryParam("province") String province,
                                        @QueryParam("valider") Integer valider,
                                        @QueryParam("typeDocument") String typeDocument,
                                        @QueryParam("ecole") String ecole,
                                        @QueryParam("provinceEducationnel") String provinceEducationnel,
                                        @QueryParam("demandeurType") String demandeurType,
                                        @QueryParam("q") String q) {
        List<Document> documents;
        boolean hasProvince = province != null && !province.trim().isEmpty();

        if (hasProvince && valider != null) {
            documents = Document.list("provinceEcole = ?1 and valider = ?2",
                    province.trim(), valider);
        } else if (hasProvince) {
            documents = Document.list("provinceEcole", province.trim());
        } else if (valider != null) {
            documents = Document.list("valider", valider);
        } else {
            documents = Document.listAll();
        }

        // Filtres optionnels pour l'interface Admin Documents.
        String typeNorm = normaliserPourTri(typeDocument);
        String ecoleNorm = normaliserPourTri(ecole);
        String provinceEduNorm = normaliserPourTri(provinceEducationnel);
        String demandeurNorm = normaliserPourTri(demandeurType);
        String recherche = normaliserPourTri(q);
        List<Document> filtres = new ArrayList<>();
        for (Document document : documents) {
            if (!typeNorm.isEmpty()
                    && !normaliserPourTri(document.documenrDemande).equals(typeNorm)) {
                continue;
            }
            if (!ecoleNorm.isEmpty()
                    && !normaliserPourTri(document.ecole).equals(ecoleNorm)) {
                continue;
            }
            if (!provinceEduNorm.isEmpty()
                    && !normaliserPourTri(document.provinceEducationnel).equals(provinceEduNorm)) {
                continue;
            }
            if (!demandeurNorm.isEmpty()) {
                boolean estAssiste = demandeurNorm.contains("assist");
                boolean docAssiste = normaliserPourTri(document.demandeurType).contains("assist");
                if (estAssiste != docAssiste) continue;
            }
            if (!recherche.isEmpty()) {
                String haystack = normaliserPourTri(
                        safeText(document.nom) + " "
                                + safeText(document.postnom) + " "
                                + safeText(document.prenom) + " "
                                + safeText(document.matricule) + " "
                                + safeText(document.documenrDemande) + " "
                                + safeText(document.ecole) + " "
                                + safeText(document.provinceEcole) + " "
                                + safeText(document.provinceEducationnel) + " "
                                + safeText(document.reference) + " "
                                + safeText(document.annee) + " "
                                + safeText(document.assistantNom));
                if (!haystack.contains(recherche)) continue;
            }
            filtres.add(document);
        }
        filtres.sort(Comparator.comparingLong(
                (Document document) -> document.id == null ? 0L : document.id).reversed());

        List<HashMap<String, Object>> docs = new LinkedList<>();
        for (Document document : filtres) {
            docs.add(documentMap(document));
        }
        return Response.ok().entity(docs).build();
    }

    private static String safeText(String valeur) {
        return valeur == null ? "" : valeur;
    }

    @Path("all/demande")
    @GET
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public List<Document> getAll(@QueryParam("province") String province,
                                 @QueryParam("district") String district,
                                 @QueryParam("valider") int valider,
                                 @QueryParam("type") int type) {
        HashMap params = new HashMap();
        params.put("provinceEcole", province);
        params.put("provinceEducationnel", district);
        params.put("valider", valider);

        return Document.list(
                "provinceEcole =:provinceEcole and provinceEducationnel =:provinceEducationnel and valider =:valider",
                params);
    }

    @Path("all/demandebymatricule")
    @GET
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public List<Document> getAll(@QueryParam("matricule") String matricule) {
        return Document.list("matricule", matricule);
    }

    // Chiffres seulement, et pas de @Consumes sur un GET : sinon cette route
    // l'emporte sur "types" et "tarifs", qui répondent alors 404.
    @Path("{id: [0-9]+}")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Document getOne(@PathParam("id") Long id) {
        return Document.findById(id);
    }

    @Path("types")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public List<String> getTypesDocuments() {
        List<String> types = new ArrayList<>(List.of(
                "Attestation d'équivalence",
                "Attestation de non délivrance de diplôme",
                "Attestation reussite (EXETAT)",
                "Brevet de spécialisation professionnelle et pédagogique",
                "Brevet professionnel",
                "Bulletin scolaire",
                "Certificat d'aptitude professionnelle en enseignement",
                "Certificat d'étude primaire",
                "Certificat de réussite à l'examen d'état",
                "Diplôme d'aptitude professionnelle",
                "Diplôme d'etat",
                "Note d'acquis de droit",
                "Performance par épreuve et par établissement",
                "Releve de côtes"
        ));

        java.util.LinkedHashSet<String> uniques = new java.util.LinkedHashSet<>(types);
        List<Document> documents = Document.listAll();
        for (Document document : documents) {
            if (document.documenrDemande != null) {
                String valeur = document.documenrDemande.trim();
                String norm = normaliserPourTri(valeur);
                boolean masque = valeur.equalsIgnoreCase("Attestation de N.D.D")
                        || norm.equals("diplome d aptitude profesionnel");
                if (!valeur.isEmpty() && !masque) {
                    uniques.add(valeur);
                }
            }
        }
        List<String> result = new ArrayList<>(uniques);
        result.sort(Comparator.comparing(DocumentScolaireController::normaliserPourTri));
        return result;
    }

    private double prixParDefaut(String typeDocument) {
        String norm = normaliserPourTri(typeDocument);
        if (norm.contains("performance")) return 1.0;
        return 8.0;
    }

    private void assurerTarifs(List<String> types) {
        for (String type : types) {
            TarifDocument tarif = TarifDocument.find("typeDocument", type).firstResult();
            if (tarif == null) {
                tarif = new TarifDocument();
                tarif.typeDocument = type;
                tarif.prix = prixParDefaut(type);
                tarif.persist();
            }
        }
    }

    @Path("tarifs")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public List<HashMap<String, Object>> getTarifsDocuments() {
        List<String> types = getTypesDocuments();
        assurerTarifs(types);
        List<HashMap<String, Object>> result = new ArrayList<>();
        for (String type : types) {
            TarifDocument tarif = TarifDocument.find("typeDocument", type).firstResult();
            HashMap<String, Object> map = new HashMap<>();
            map.put("typeDocument", type);
            map.put("prix", tarif == null ? prixParDefaut(type) : tarif.prix);
            result.add(map);
        }
        return result;
    }

    @Path("tarifs")
    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Response enregistrerTarifsDocuments(List<Map<String, Object>> payload) {
        if (payload == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "Liste de tarifs manquante"))
                    .build();
        }
        for (Map<String, Object> item : payload) {
            String type = texte(item.get("typeDocument"));
            if (type.isEmpty()) {
                type = texte(item.get("type"));
            }
            if (type.isEmpty()) continue;
            double prix = 0;
            Object valeur = item.get("prix");
            if (valeur instanceof Number) {
                prix = ((Number) valeur).doubleValue();
            } else if (valeur != null) {
                try {
                    prix = Double.parseDouble(valeur.toString().trim().replace(",", "."));
                } catch (Exception e) {
                    return Response.status(Response.Status.BAD_REQUEST)
                            .entity(Map.of("error", "Prix invalide pour " + type))
                            .build();
                }
            }
            if (prix < 0) {
                return Response.status(Response.Status.BAD_REQUEST)
                        .entity(Map.of("error", "Le prix ne peut pas être négatif : " + type))
                        .build();
            }
            TarifDocument tarif = TarifDocument.find("typeDocument", type).firstResult();
            if (tarif == null) {
                tarif = new TarifDocument();
                tarif.typeDocument = type;
                tarif.prix = prix;
                tarif.persist();
            } else {
                tarif.prix = prix;
            }
        }
        return Response.ok(getTarifsDocuments()).build();
    }

    @Path("dossier/{id}")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Response getDossier(@PathParam("id") Long id) {
        Document document = Document.findById(id);
        if (document == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(Map.of("error", "Demande introuvable"))
                    .build();
        }
        HashMap<String, Object> documentInfo = documentMap(document);
        enrichirResultat(document, documentInfo);
        Map<String, Object> dossier = new HashMap<>();
        dossier.put("document", documentInfo);
        dossier.put("historique", historiqueList(id));
        dossier.put("resultatValidation", resultatService.validationCourante(id));
        return Response.ok(dossier).build();
    }

    @Path("historique/all")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public List<HashMap<String, Object>> getHistoriqueGlobal() {
        List<DocumentHistorique> items = new ArrayList<>(DocumentHistorique.listAll());
        items.sort(Comparator.comparingLong(
                (DocumentHistorique h) -> h.id == null ? 0L : h.id).reversed());
        List<HashMap<String, Object>> result = new ArrayList<>();
        for (DocumentHistorique item : items) {
            HashMap<String, Object> map = new HashMap<>();
            map.put("id", item.id);
            map.put("documentId", item.documentId);
            map.put("action", item.action);
            map.put("statut", item.statut);
            map.put("ancienStatut", item.ancienStatut);
            map.put("raison", item.raison);
            map.put("auteur", item.auteur);
            map.put("auteurMatricule", item.auteurMatricule);
            map.put("date", item.date);
            Document document = item.documentId == null ? null
                    : Document.findById(item.documentId);
            if (document != null) {
                map.put("typeDocument", document.documenrDemande);
                map.put("referenceDocument", document.reference);
                map.put("ecole", document.ecole);
                map.put("provinceEducationnel", document.provinceEducationnel);
                String demandeur = ((document.nom == null ? "" : document.nom) + " "
                        + (document.postnom == null ? "" : document.postnom) + " "
                        + (document.prenom == null ? "" : document.prenom)).trim();
                map.put("demandeur", demandeur);
            }
            result.add(map);
        }
        return result;
    }

    @Path("historique/{id}")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public List<HashMap<String, Object>> getHistorique(@PathParam("id") Long id) {
        return historiqueList(id);
    }

    @Path("piecejointe/{id}")
    @GET
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public byte[] getPiecejointe(@PathParam("id") Long id) {
        Document document = Document.findById(id);
        if (document == null || document.photo == null) {
            return new byte[0];
        }
        return document.photo;
    }

    @Path("procuration/{id}")
    @GET
    @Produces(MediaType.WILDCARD)
    public Response getProcuration(@PathParam("id") Long id) {
        Document document = Document.findById(id);
        if (document == null || document.procuration == null
                || document.procuration.length == 0) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("Procuration introuvable")
                    .type(MediaType.TEXT_PLAIN)
                    .build();
        }
        String ext = document.procurationExt == null
                ? "" : document.procurationExt.trim().toLowerCase();
        if (ext.startsWith(".")) ext = ext.substring(1);
        String nom = document.procurationNom == null
                ? "" : document.procurationNom.trim().replaceAll("[\\r\\n\"]", "_");
        if (nom.isEmpty()) {
            nom = "procuration-" + document.id + (ext.isEmpty() ? "" : "." + ext);
        }
        return Response.ok(document.procuration, mediaTypePourProcuration(ext))
                .header("Content-Disposition", "inline; filename=\"" + nom + "\"")
                .header("Cache-Control", "no-cache")
                .build();
    }

    @Path("decision/{id}")
    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Response decider(@PathParam("id") Long id, Map<String, Object> payload) {
        Document document = Document.findById(id);
        if (document == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(Map.of("error", "Demande introuvable"))
                    .build();
        }

        int ancienStatut = document.valider;
        int status = entier(payload.get("status"), document.valider);
        String raison = texte(payload.get("raison"));
        String admin = texte(payload.get("admin"));
        String matricule = texte(payload.get("matricule"));

        if (status < 0 || status > 3) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "Statut invalide"))
                    .build();
        }

        if (status == 1 && resultatService.requiertResultat(document.documenrDemande)
                && !resultatService.aValidationApprouvee(document.id)) {
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("error", "Le résultat d'archive doit être comparé et validé "
                            + "par un administrateur avant la génération du document."))
                    .build();
        }

        document.valider = status;
        document.raison = raison;
        document.validerPar = admin;
        document.validerParMatricule = matricule;
        document.dateValidation = maintenant();
        ensurePublicToken(document);
        ensureNumeroDocument(document);

        ajouterHistorique(document.id, actionPourStatut(status), status,
                ancienStatut, raison, admin, matricule);

        HashMap<String, Object> documentInfo = documentMap(document);
        enrichirResultat(document, documentInfo);
        Map<String, Object> result = new HashMap<>();
        result.put("document", documentInfo);
        result.put("historique", historiqueList(document.id));
        return Response.ok(result).build();
    }

    @Path("update/{id}/{status}")
    @PUT
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Response setStatus(@PathParam("id") Long id,
                          @PathParam("status") int status,
                          @QueryParam("admin") String admin,
                          @QueryParam("matricule") String matricule,
                          String raison) {
        Document document = Document.findById(id);
        if (document == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        if (status == 1 && resultatService.requiertResultat(document.documenrDemande)
                && !resultatService.aValidationApprouvee(document.id)) {
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("error", "Le résultat d'archive doit être validé avant la génération."))
                    .build();
        }
        int ancienStatut = document.valider;
        document.valider = status;
        document.raison = raison;
        document.validerPar = admin == null ? document.validerPar : admin;
        document.validerParMatricule =
                matricule == null ? document.validerParMatricule : matricule;
        document.dateValidation = maintenant();

        ajouterHistorique(document.id, actionPourStatut(status), status,
                ancienStatut, raison, document.validerPar,
                document.validerParMatricule);
        return Response.noContent().build();
    }

    @Path("saturer/{id}/{cenome}/{status}")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Response setExpirer(@PathParam("id") Long id,
                           @PathParam("cenome") String cenome,
                           @PathParam("status") int status) {
        Document document = Document.findById(id);
        if (document == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        if (status == 1 && resultatService.requiertResultat(document.documenrDemande)
                && !resultatService.aValidationApprouvee(document.id)) {
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("error", "Le résultat d'archive doit être validé avant la génération."))
                    .build();
        }
        int ancienStatut = document.valider;
        document.valider = status;
        if (document.validerPar == null || document.validerPar.trim().isEmpty()) {
            document.validerPar = cenome;
        }
        document.dateValidation = maintenant();

        ajouterHistorique(document.id, actionPourStatut(status), status,
                ancienStatut, null, cenome, "");
        return Response.noContent().build();
    }

    @Path("statusdem")
    @GET
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Document getStatus(@QueryParam("id") Long id) {
        return Document.findById(id);
    }

    @Path("qrcode/{token}")
    @GET
    @Produces("image/png")
    public Response getQrCode(@PathParam("token") String token) {
        Document document = Document.find("publicToken", token).firstResult();
        if (document == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        String url = publicUrl(document);
        byte[] png = templateService.genererQrCode(url, 360);
        return Response.ok(png)
                .type("image/png")
                .header("Cache-Control", "no-cache")
                .build();
    }

    @Path("public/{token}/pdf")
    @GET
    @Produces("application/pdf")
    @Transactional
    public Response getPublicDocumentPdf(@PathParam("token") String token) {
        Document document = Document.find("publicToken", token).firstResult();
        if (document == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        if (document.valider != 1) {
            return Response.status(Response.Status.FORBIDDEN)
                    .entity("Document en attente de validation")
                    .type(MediaType.TEXT_PLAIN)
                    .build();
        }
        resultatService.chargerDansDocument(document);
        ensureNumeroDocument(document);
        byte[] qr = templateService.genererQrCode(publicUrl(document), 360);
        byte[] logo = chargerRessource("META-INF/resources/logo_inspection_generale.png");
        byte[] cachet = chargerRessource("META-INF/resources/cachet_inspection_generale.png");
        byte[] signature = chargerRessource(
                "META-INF/resources/signature_inspection_generale.png");
        byte[] pdf = templateService.genererPdf(document, qr, logo, cachet, signature);
        return Response.ok(pdf)
                .type("application/pdf")
                .header("Content-Disposition",
                        "inline; filename=\"document-" + document.id + ".pdf\"")
                .header("Cache-Control", "no-cache")
                .build();
    }

    @Path("public/{token}/photo")
    @GET
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    @Transactional
    public Response getPublicDocumentPhoto(@PathParam("token") String token) {
        Document document = Document.find("publicToken", token).firstResult();
        if (document == null || document.photo == null || document.photo.length == 0) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        String ext = document.ext1 == null ? "" : document.ext1.toLowerCase();
        String type = ext.contains("png") ? "image/png"
                : ext.contains("jpg") || ext.contains("jpeg") ? "image/jpeg"
                : MediaType.APPLICATION_OCTET_STREAM;
        return Response.ok(document.photo)
                .type(type)
                .header("Cache-Control", "no-cache")
                .build();
    }

    @Path("public/{token}")
    @GET
    @Produces(MediaType.TEXT_HTML)
    @Transactional
    public Response getPublicDocument(@PathParam("token") String token) {
        Document document = Document.find("publicToken", token).firstResult();
        if (document == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .type("text/html; charset=utf-8")
                    .entity(templateService.pageAttente(null))
                    .build();
        }
        if (document.valider != 1) {
            return Response.ok(templateService.pageAttente(document))
                    .type("text/html; charset=utf-8")
                    .build();
        }
        resultatService.chargerDansDocument(document);
        ensureNumeroDocument(document);
        String base = baseUrl();
        String url = base + "/documentscolaire/public/" + document.publicToken;
        String qr = base + "/documentscolaire/qrcode/" + document.publicToken;
        String logo = base + "/logo_inspection_generale.png";
        String cachet = base + "/cachet_inspection_generale.png";
        String signature = base + "/signature_inspection_generale.png";
        String html = templateService.genererHtml(
                document, url, qr, logo, cachet, signature);
        return Response.ok(html)
                .type("text/html; charset=utf-8")
                .header("Cache-Control", "no-cache")
                .build();
    }
}
