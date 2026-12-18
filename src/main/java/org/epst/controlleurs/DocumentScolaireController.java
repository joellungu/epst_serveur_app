package org.epst.controlleurs;

import org.epst.models.document_scolaire.documents.Document;
import org.epst.models.document_scolaire.documents.DocumentHistorique;
import org.epst.models.document_scolaire.documents.DocumentMetier;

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

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private String maintenant() {
        return LocalDateTime.now().format(DATE_FORMAT);
    }

    private static String texte(Object value) {
        return value == null ? "" : value.toString().trim();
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
        return doc;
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
        d.persist();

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
                                        @QueryParam("valider") Integer valider) {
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

        documents.sort(Comparator.comparingLong(
                (Document document) -> document.id == null ? 0L : document.id).reversed());

        List<HashMap<String, Object>> docs = new LinkedList<>();
        for (Document document : documents) {
            docs.add(documentMap(document));
        }
        return Response.ok().entity(docs).build();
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

    @Path("{id}")
    @GET
    @Consumes(MediaType.APPLICATION_JSON)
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
                "Diplôme d'etat",
                "Diplôme d'aptitude profesionnel",
                "Brevet professionnel",
                "Bulletin scolaire",
                "Certificat d'étude primaire",
                "Note d'acquis de droit",
                "Attestation reussite (EXETAT)",
                "Attestation de N.D.D",
                "Releve de côtes",
                "Performance par épreuve et par établissement",
                "Attestation d'équivalence",
                "Certificat de réussite à l'examen d'état",
                "Attestation de non délivrance de diplôme"
        ));

        java.util.LinkedHashSet<String> uniques = new java.util.LinkedHashSet<>(types);
        List<Document> documents = Document.listAll();
        for (Document document : documents) {
            if (document.documenrDemande != null
                    && !document.documenrDemande.trim().isEmpty()) {
                uniques.add(document.documenrDemande.trim());
            }
        }
        return new ArrayList<>(uniques);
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
        Map<String, Object> dossier = new HashMap<>();
        dossier.put("document", documentMap(document));
        dossier.put("historique", historiqueList(id));
        return Response.ok(dossier).build();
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

        document.valider = status;
        document.raison = raison;
        document.validerPar = admin;
        document.validerParMatricule = matricule;
        document.dateValidation = maintenant();

        ajouterHistorique(document.id, actionPourStatut(status), status,
                ancienStatut, raison, admin, matricule);

        Map<String, Object> result = new HashMap<>();
        result.put("document", documentMap(document));
        result.put("historique", historiqueList(document.id));
        return Response.ok(result).build();
    }

    @Path("update/{id}/{status}")
    @PUT
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public void setStatus(@PathParam("id") Long id,
                          @PathParam("status") int status,
                          @QueryParam("admin") String admin,
                          @QueryParam("matricule") String matricule,
                          String raison) {
        Document document = Document.findById(id);
        if (document == null) {
            return;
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
    }

    @Path("saturer/{id}/{cenome}/{status}")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public void setExpirer(@PathParam("id") Long id,
                           @PathParam("cenome") String cenome,
                           @PathParam("status") int status) {
        Document document = Document.findById(id);
        if (document == null) {
            return;
        }
        int ancienStatut = document.valider;
        document.valider = status;
        if (document.validerPar == null || document.validerPar.trim().isEmpty()) {
            document.validerPar = cenome;
        }
        document.dateValidation = maintenant();

        ajouterHistorique(document.id, actionPourStatut(status), status,
                ancienStatut, null, cenome, "");
    }

    @Path("statusdem")
    @GET
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Document getStatus(@QueryParam("id") Long id) {
        return Document.findById(id);
    }
}
