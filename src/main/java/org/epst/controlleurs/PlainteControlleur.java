package org.epst.controlleurs;


import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.mailjet.client.ClientOptions;
import com.mailjet.client.MailjetClient;
import com.mailjet.client.MailjetRequest;
import com.mailjet.client.MailjetResponse;
import com.mailjet.client.errors.MailjetException;
import com.mailjet.client.errors.MailjetSocketTimeoutException;
import com.mailjet.client.resource.Emailv31;
import org.epst.beans.NoteTraitementBean;
import org.epst.beans.Plainte;
import org.epst.beans.PlainteAction;
import org.epst.beans.ThematiquePlainte;
import org.epst.models.ModelNoteTraitement;
import org.epst.models.ModelPlainte;
import org.epst.models.Note_traitement;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.json.JSONArray;
import org.json.JSONObject;

import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
//import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/plainte")
public class PlainteControlleur {
    
    private static final ObjectMapper mapper = new ObjectMapper();
    private static final DateTimeFormatter DATE_ACTION =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final List<String> THEMATIQUES_DEFAUT = List.of(
            "Gratuité de l'enseignement",
            "Violences basées sur le genre",
            "Diplôme d'état",
            "Examen d'état",
            "TENAFEP",
            "TENASOP",
            "Mesure disciplinaire",
            "Suspension",
            "Salaire ou prime",
            "Corruption",
            "Matricule",
            "Autres..."
    );
    //ModelPlainte modelPlainte = new ModelPlainte();

    private static String txt(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    private static int nb(Object value, int fallback) {
        if (value instanceof Number) return ((Number) value).intValue();
        if (value == null) return fallback;
        try {
            return Integer.parseInt(value.toString().trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String actionDepuisStatut(int statut) {
        switch (statut) {
            case 1:
                return "envoyer_admin";
            case 2:
                return "traitement";
            case 3:
                return "classement";
            default:
                return "mise_a_jour";
        }
    }

    private static String normaliserLibelle(String valeur) {
        if (valeur == null) return "";
        return java.text.Normalizer.normalize(valeur, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase();
    }

    private void assurerThematiquesParDefaut() {
        if (ThematiquePlainte.count() > 0) return;
        for (int i = 0; i < THEMATIQUES_DEFAUT.size(); i++) {
            new ThematiquePlainte(THEMATIQUES_DEFAUT.get(i), i).persist();
        }
    }

    private List<ThematiquePlainte> thematiquesOrdonnees() {
        List<ThematiquePlainte> liste = new ArrayList<>(ThematiquePlainte.listAll());
        liste.sort(Comparator.comparingInt((ThematiquePlainte t) -> t.ordre)
                .thenComparingLong(t -> t.id == null ? 0L : t.id));
        return liste;
    }

    @Path("/thematiques")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public List<String> getThematiques() {
        assurerThematiquesParDefaut();
        List<String> result = new ArrayList<>();
        for (ThematiquePlainte thematique : thematiquesOrdonnees()) {
            result.add(thematique.libelle);
        }
        return result;
    }

    @Path("/thematiques")
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Response ajouterThematique(Map<String, Object> payload) {
        assurerThematiquesParDefaut();
        String libelle = txt(payload.get("libelle"));
        if (libelle.isEmpty()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "Le libellé de la thématique est obligatoire."))
                    .build();
        }
        String normalise = normaliserLibelle(libelle);
        List<ThematiquePlainte> existantes = thematiquesOrdonnees();
        int ordreMax = -1;
        for (ThematiquePlainte existante : existantes) {
            if (normaliserLibelle(existante.libelle).equals(normalise)) {
                return Response.status(Response.Status.CONFLICT)
                        .entity(Map.of("error", "Cette thématique existe déjà."))
                        .build();
            }
            ordreMax = Math.max(ordreMax, existante.ordre);
        }
        ThematiquePlainte nouvelle = new ThematiquePlainte(libelle, ordreMax + 1);
        nouvelle.persist();
        Map<String, Object> reponse = new HashMap<>();
        reponse.put("id", nouvelle.id);
        reponse.put("libelle", nouvelle.libelle);
        reponse.put("ordre", nouvelle.ordre);
        reponse.put("index", nouvelle.ordre);
        return Response.status(Response.Status.CREATED).entity(reponse).build();
    }

    private static void journaliser(Plainte plainte, String action, int statutAvant,
                                    String auteur, String matricule, int role, String note) {
        PlainteAction journal = new PlainteAction();
        journal.plainteId = plainte.id;
        journal.reference = txt(plainte.reference);
        journal.thematique = txt(plainte.id_tiquet);
        journal.action = action;
        journal.statutAvant = statutAvant;
        journal.statutApres = plainte.id_statut;
        journal.auteur = txt(auteur).isEmpty() ? "Administration" : txt(auteur);
        journal.auteurMatricule = txt(matricule);
        journal.roleAuteur = role;
        journal.date = LocalDateTime.now().format(DATE_ACTION);
        journal.note = txt(note);
        journal.persist();
    }
    
    @Path("/{id}")
    @GET()
    @Produces(MediaType.APPLICATION_JSON)
    public Plainte getPlainte(@PathParam("id") Long id) {
        Plainte u = Plainte.findById(id);
        //Todo todo = new Todo();
        //todo.setSummary(id);
        //todo.setDescription("Application JSON Todo Description");
        return u;
    }

    @Path("/all/{statut}")
    @GET()
    @Produces(MediaType.APPLICATION_JSON)
    public List<Plainte> getAllPlaintes(@PathParam("statut") int statut) {
        //
        System.out.println("Le id_statut: "+statut);
        List<Plainte> listeU = new LinkedList<>();
        try{
            listeU = Plainte.listAll();
            listeU = listeU.stream().filter((r)-> r.id_statut == statut ).collect(Collectors.toList());
            //("id_statut",statut);
            listeU.forEach((e)->{System.out.println("le id vaut: "+e.id);});
        }catch (Exception ex){
            System.out.println("Erreur du à: "+ex.getMessage());
        }

        return listeU;//Arrays.asList(todo,todo2);
    }

    @Path("/all")
    @GET()
    @Produces(MediaType.APPLICATION_JSON)
    public List<Plainte> getAllPlaintess() {
        //
        //System.out.println("Le id_statut: "+statut);
        List<Plainte> listeU = new LinkedList<>();
        try{
            listeU = Plainte.listAll();
            //listeU = listeU.stream().filter((r)-> r.id_statut == statut ).collect(Collectors.toList());
            //("id_statut",statut);
            //listeU.forEach((e)->{System.out.println("le id vaut: "+e.id);});
        }catch (Exception ex){
            System.out.println("Erreur du à: "+ex.getMessage());
        }

        return listeU;//Arrays.asList(todo,todo2);
    }


    @Path("/reference/{reference}")
    @GET()
    @Produces(MediaType.APPLICATION_JSON)
    public List<Plainte> getAllPlaintesR(@PathParam("reference") String reference) {
        //
        List<Plainte> listeU = Plainte.list("reference",reference);

        return listeU;//Arrays.asList(todo,todo2);
    }

    //@Path("")
    @POST()
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Response savetPlainte(Plainte plainte) {
        boolean estVbg = "1".equals(txt(plainte.id_tiquet));
        if (estVbg) {
            // Les plaintes VBG sont transmises directement par e-mail au point focal
            // et ne doivent pas etre manipulees par les agents de premier ordre.
            plainte.id_statut = 1;
        }
        plainte.persist();
        journaliser(
                plainte,
                estVbg ? "transmission_vbg" : "creation",
                0,
                estVbg ? "Systeme (e-mail direct VBG)" : txt(plainte.envoyeur),
                "",
                99,
                estVbg
                        ? "Transmission directe par e-mail - hors circuit des agents de premier ordre"
                        : ""
        );

        System.out.println("votre element: "+
                plainte.getTelephone()+":\n__:"+
                plainte.getDate()+":\n__:"+
                plainte.getEmail()+":\n__:"+
                plainte.getEnvoyeur()+":\n__:"
        );
        //

        ObjectNode json = mapper.createObjectNode();
        json.put("save", plainte.id);
        
        return Response.status(Response.Status.CREATED).entity(json).build();
    }

    @Path("/actions")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public List<PlainteAction> getActions() {
        List<PlainteAction> actions = new ArrayList<>(PlainteAction.listAll());
        actions.sort(Comparator.comparingLong(
                a -> a.id == null ? 0L : a.id));
        return actions;
    }

    @Path("/actions/{reference}")
    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public List<PlainteAction> getActionsByReference(@PathParam("reference") String reference) {
        List<PlainteAction> actions = new ArrayList<>(
                PlainteAction.list("reference", reference));
        actions.sort(Comparator.comparingLong(
                a -> a.id == null ? 0L : a.id));
        return actions;
    }

    @Path("/action")
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Response enregistrerAction(Map<String, Object> payload) {
        Long id = null;
        Object idBrut = payload.get("id") != null ? payload.get("id") : payload.get("plainteId");
        if (idBrut != null) {
            try {
                id = Long.parseLong(idBrut.toString().trim());
            } catch (Exception ignored) {
                id = null;
            }
        }
        if (id == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "Identifiant de plainte manquant"))
                    .build();
        }
        Plainte plainte = Plainte.findById(id);
        if (plainte == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(Map.of("error", "Plainte introuvable"))
                    .build();
        }
        int statutAvant = plainte.id_statut;
        int statut = nb(payload.get("statut"), statutAvant);
        int role = nb(payload.get("role"), 0);
        if (role == 2 && statut == 2) {
            return Response.status(Response.Status.FORBIDDEN)
                    .entity(Map.of(
                            "error",
                            "Le profil MGP orientation ne peut pas traiter une plainte."))
                    .build();
        }
        plainte.id_statut = statut;
        String action = txt(payload.get("action"));
        if (action.isEmpty()) {
            action = actionDepuisStatut(statut);
        }
        String auteur = txt(payload.get("auteur"));
        String matricule = txt(payload.get("matricule"));
        String note = txt(payload.get("note"));
        journaliser(plainte, action, statutAvant, auteur, matricule, role, note);
        if (!note.isEmpty()) {
            Note_traitement nt = new Note_traitement();
            nt.nom_admin = auteur;
            nt.reference = plainte.reference;
            nt.note = note;
            nt.persist();
        }
        ObjectNode json = mapper.createObjectNode();
        json.put("status", "ok");
        json.put("statut", statut);
        return Response.status(Response.Status.CREATED).entity(json).build();
    }

    @PUT()
    @Produces(MediaType.APPLICATION_JSON)
    @Transactional
    public Response updatePlainte(Plainte plainte) {
        Plainte plainte1 = Plainte.findById(plainte.id);
        if(plainte1 == null){
            return Response.serverError().build();
        }
        int statutAvant = plainte1.id_statut;
        /*
        String envoyeur,
        String telephone,
        String email,
        String destinateur,
        String id_tiquet,
        String message,
        String id_statut,
        String piecejointe_id,
        String reference,
        String date,
        String province
         */
        //
        plainte1.envoyeur = plainte.envoyeur;
        plainte1.telephone = plainte.telephone;
        plainte1.email = plainte.email;
        plainte1.destinateur = plainte.destinateur;
        plainte1.id_tiquet = plainte.id_tiquet;
        plainte1.message = plainte.message;
        plainte1.id_statut = plainte.id_statut;
        plainte1.piecejointe_id = plainte.piecejointe_id;
        plainte1.reference = plainte.reference;
        plainte1.date = plainte.date;
        plainte1.province = plainte.province;
        //
        // Ne pas ecraser les informations d'identite avec des valeurs absentes
        // (clients anciens qui n'envoyent pas ces champs).
        if (plainte.nom != null) plainte1.nom = plainte.nom;
        if (plainte.postnom != null) plainte1.postnom = plainte.postnom;
        if (plainte.prenom != null) plainte1.prenom = plainte.prenom;
        if (plainte.sexe != null) plainte1.sexe = plainte.sexe;
        if (plainte.etablissement != null) plainte1.etablissement = plainte.etablissement;
        if (plainte.profil != null) plainte1.profil = plainte.profil;
        if (plainte.province_education != null) plainte1.province_education = plainte.province_education;
        if (plainte.latitude != 0 || plainte1.latitude == 0) plainte1.latitude = plainte.latitude;
        if (plainte.longitude != 0 || plainte1.longitude == 0) plainte1.longitude = plainte.longitude;
        if (plainte.demandeurType != null) plainte1.demandeurType = plainte.demandeurType;
        if (plainte.assistantNom != null) plainte1.assistantNom = plainte.assistantNom;
        if (plainte.assistantPostnom != null) plainte1.assistantPostnom = plainte.assistantPostnom;
        if (plainte.assistantPrenom != null) plainte1.assistantPrenom = plainte.assistantPrenom;
        if (plainte.assistantTelephone != null) plainte1.assistantTelephone = plainte.assistantTelephone;
        if (plainte.assistantAffinite != null) plainte1.assistantAffinite = plainte.assistantAffinite;
        //
        if (statutAvant != plainte1.id_statut) {
            // Kept for compatibility when the old PUT endpoint is used.
            journaliser(plainte1, actionDepuisStatut(plainte1.id_statut), statutAvant,
                    "Administration", "", 0, "Mise a jour via API");
        }
        //
        ObjectNode json = mapper.createObjectNode();
        //
        json.put("mettre à jour", plainte1.id);
        return Response.status(Response.Status.CREATED).entity(json).build();
    }

    @Path("/noter")
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response noterMa(NoteTraitementBean noteTraitementBean){//
        noteTraitementBean.persist();
        ObjectNode json = mapper.createObjectNode();
        json.put("status", "v");
        return Response.status(Response.Status.CREATED).entity("ok").build();
    }

}
/*
"<h3>Voici le lien du fichier<br><br><a href=\"https://www.mailjet.com/\">Mailjet</a>!</h3><h4>"+message+"</h4>"
<video width="320" height="240" autoplay><source src="movie.mp4" type="https://flutter.github.io/assets-for-api-docs/assets/videos/bee.mp4"></video>
 */