package org.epst.controlleurs;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.epst.models.document_scolaire.documents.DocumentResultatImport;
import org.epst.services.BibliothequeStorageService;
import org.epst.services.DocumentResultatImportStore;
import org.epst.services.DocumentResultatImportWorker;
import org.epst.services.DocumentResultatService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Import national des résultats, avec envoi direct du fichier vers le stockage objet. */
@Path("documentscolaire/resultats")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class DocumentResultatImportResource {
    private static final Set<String> FORMATS = Set.of("csv", "xlsx");

    @Inject BibliothequeStorageService storage;
    @Inject DocumentResultatImportStore imports;
    @Inject DocumentResultatImportWorker worker;
    @Inject DocumentResultatService resultats;

    public static class DemarrerImport {
        public String typeDocument;
        public String anneeScolaire;
        public String nomFichier;
        public String contentType;
        public String acteur;
        public String sha256;
    }

    public static class MappageRequest {
        public Map<String, Object> identite;
        public Map<String, Object> champsDocument;
    }

    public static class ValidationRequest {
        public Long importId;
        public Long ligneId;
        public String action;
        public String acteur;
        public String raison;
    }

    @POST
    @Path("imports")
    public Response demarrerImport(DemarrerImport request) {
        if (request == null || blank(request.typeDocument)
                || blank(request.anneeScolaire) || blank(request.nomFichier)) {
            return badRequest("Type de document, année et nom du fichier obligatoires.");
        }
        String extension = extension(request.nomFichier);
        if (!FORMATS.contains(extension)) {
            return badRequest("Format non pris en charge. Choisissez un fichier .xlsx ou .csv.");
        }
        String empreinte = request.sha256 == null
                ? "" : request.sha256.trim().toLowerCase(java.util.Locale.ROOT);
        if (!empreinte.isEmpty() && !empreinte.matches("[0-9a-f]{64}")) {
            return badRequest("Empreinte SHA-256 invalide.");
        }
        String typeDocument = request.typeDocument.trim();
        String anneeScolaire = request.anneeScolaire.trim();
        if (!empreinte.isEmpty()) {
            DocumentResultatImport doublon = imports.trouverDoublonEmpreinte(
                    typeDocument, anneeScolaire, empreinte);
            if (doublon != null) {
                Map<String, Object> corps = new LinkedHashMap<>();
                corps.put("error", "Ce fichier a déjà été déployé (import #"
                        + doublon.id + " : " + text(doublon.nomFichier)
                        + " — " + text(doublon.typeDocument)
                        + " / " + text(doublon.anneeScolaire) + ").");
                Map<String, Object> info = new LinkedHashMap<>();
                info.put("id", doublon.id);
                info.put("nomFichier", doublon.nomFichier);
                info.put("typeDocument", doublon.typeDocument);
                info.put("anneeScolaire", doublon.anneeScolaire);
                info.put("statut", doublon.statut);
                corps.put("doublon", info);
                return Response.status(Response.Status.CONFLICT).entity(corps).build();
            }
        }
        if (!storage.isConfigured()) {
            return Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .entity(Map.of("error", "Le stockage objet des imports n'est pas configuré."))
                    .build();
        }
        DocumentResultatImport item = imports.creer(
                typeDocument, anneeScolaire,
                request.nomFichier.trim(), request.contentType,
                blank(request.acteur) ? "Admin" : request.acteur.trim(),
                empreinte);
        try {
            BibliothequeStorageService.UploadTarget target =
                    storage.createDocumentImportUploadTarget(
                            item.id, item.nomFichier, item.contentType);
            imports.definirObjet(item.id, target.objectKey());
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("id", item.id);
            response.put("uploadUrl", target.uploadUrl());
            response.put("objectKey", target.objectKey());
            response.put("headers", target.headers());
            response.put("expiresAt", target.expiresAt().toString());
            response.put("maxFileSizeBytes", storage.maxFileSizeBytes());
            return Response.status(Response.Status.CREATED).entity(response).build();
        } catch (RuntimeException error) {
            imports.echouer(item.id, error.getMessage());
            return Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .entity(Map.of("error", message(error)))
                    .build();
        }
    }

    @POST
    @Path("imports/{id}/finaliser")
    public Response finaliser(@PathParam("id") Long id) {
        DocumentResultatImport item = imports.obtenir(id);
        if (item == null) return notFound("Import introuvable.");
        if (!storage.isKeyForDocumentImport(id, item.objetS3)) {
            return badRequest("Fichier d'import non associé à cette session.");
        }
        try {
            BibliothequeStorageService.StoredObject object = storage.headObject(item.objetS3);
            if (object.size() <= 0) return badRequest("Le fichier téléversé est vide.");
            if (object.size() > storage.maxFileSizeBytes()) {
                return Response.status(Response.Status.REQUEST_ENTITY_TOO_LARGE)
                        .entity(Map.of("error", "Le fichier dépasse la limite de stockage autorisée."))
                        .build();
            }
        } catch (RuntimeException error) {
            return badRequest("Le fichier n'est pas encore disponible dans le stockage objet.");
        }
        if (!imports.mettreEnAttente(id)) {
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("error", "Cet import a déjà été envoyé au traitement."))
                    .build();
        }
        worker.planifier(id);
        return Response.accepted(Map.of("id", id, "statut", "A_TRAITER")).build();
    }

    @GET
    @Path("imports")
    public List<Map<String, Object>> lister(@QueryParam("typeDocument") String typeDocument,
                                             @QueryParam("annee") String annee) {
        return imports.lister(typeDocument, annee);
    }

    @GET
    @Path("imports/{id}")
    public Response obtenir(@PathParam("id") Long id) {
        Map<String, Object> item = imports.details(id);
        return item == null ? notFound("Import introuvable.") : Response.ok(item).build();
    }

    @PUT
    @Path("imports/{id}/mappage")
    public Response enregistrerMappage(@PathParam("id") Long id, MappageRequest request) {
        if (request == null || request.identite == null || request.champsDocument == null) {
            return badRequest("Le mappage des colonnes est incomplet.");
        }
        boolean aCleDeComparaison = java.util.stream.Stream.of(
                        "nomComplet", "nom", "postnom", "prenom", "dateNaissance", "reference")
                .map(request.identite::get)
                .anyMatch(value -> !blank(text(value)));
        if (!aCleDeComparaison) {
            return badRequest("Mappez au moins une colonne de nom, date de naissance ou référence.");
        }
        Map<String, Object> mapping = Map.of(
                "identite", request.identite,
                "champsDocument", request.champsDocument);
        if (!imports.enregistrerMappage(id, mapping)) {
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("error", "L'import n'est pas prêt à recevoir son mappage."))
                    .build();
        }
        worker.planifier(id);
        return Response.accepted(Map.of("id", id, "statut", "INDEXATION")).build();
    }

    @POST
    @Path("imports/{id}/relancer")
    public Response relancer(@PathParam("id") Long id) {
        if (!imports.relancer(id)) return Response.status(Response.Status.CONFLICT)
                .entity(Map.of("error", "Cet import ne peut pas être relancé."))
                .build();
        worker.planifier(id);
        return Response.accepted(Map.of("id", id, "statut", "A_TRAITER")).build();
    }

    @GET
    @Path("demandes/{documentId}/candidats")
    public Response candidats(@PathParam("documentId") Long documentId,
                              @QueryParam("importId") Long importId) {
        if (importId == null) return badRequest("Sélectionnez un import de résultats.");
        return Response.ok(resultats.candidats(documentId, importId)).build();
    }

    @GET
    @Path("demandes/{documentId}/validation")
    public Response validationCourante(@PathParam("documentId") Long documentId) {
        Map<String, Object> result = resultats.validationCourante(documentId);
        return result == null ? Response.noContent().build() : Response.ok(result).build();
    }

    @POST
    @Path("demandes/{documentId}/validation")
    public Response valider(@PathParam("documentId") Long documentId,
                            ValidationRequest request) {
        if (request == null || request.importId == null || request.ligneId == null) {
            return badRequest("Import et ligne du fichier obligatoires.");
        }
        try {
            Map<String, Object> result = resultats.valider(
                    documentId, request.importId, request.ligneId,
                    request.action, request.acteur, request.raison);
            return result == null ? notFound("Demande introuvable.") : Response.ok(result).build();
        } catch (IllegalArgumentException | IllegalStateException error) {
            return Response.status(Response.Status.CONFLICT)
                    .entity(Map.of("error", message(error)))
                    .build();
        }
    }

    private static Response badRequest(String message) {
        return Response.status(Response.Status.BAD_REQUEST)
                .entity(Map.of("error", message)).build();
    }

    private static Response notFound(String message) {
        return Response.status(Response.Status.NOT_FOUND)
                .entity(Map.of("error", message)).build();
    }

    private static String extension(String value) {
        int point = value.lastIndexOf('.');
        return point < 0 ? "" : value.substring(point + 1).toLowerCase(java.util.Locale.ROOT);
    }

    private static String text(Object value) { return value == null ? "" : value.toString(); }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static String message(Throwable error) {
        return blank(error.getMessage()) ? "Erreur de traitement." : error.getMessage();
    }
}
