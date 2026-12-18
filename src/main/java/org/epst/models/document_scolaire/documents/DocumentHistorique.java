package org.epst.models.document_scolaire.documents;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;

@Entity
public class DocumentHistorique extends PanacheEntity {
    public Long documentId;
    public String action;
    public int statut;
    public Integer ancienStatut;
    @Lob
    public String raison;
    public String auteur;
    public String auteurMatricule;
    public String date;

    public Long getDocumentId() {
        return documentId;
    }

    public void setDocumentId(Long documentId) {
        this.documentId = documentId;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public int getStatut() {
        return statut;
    }

    public void setStatut(int statut) {
        this.statut = statut;
    }

    public Integer getAncienStatut() {
        return ancienStatut;
    }

    public void setAncienStatut(Integer ancienStatut) {
        this.ancienStatut = ancienStatut;
    }

    public String getRaison() {
        return raison;
    }

    public void setRaison(String raison) {
        this.raison = raison;
    }

    public String getAuteur() {
        return auteur;
    }

    public void setAuteur(String auteur) {
        this.auteur = auteur;
    }

    public String getAuteurMatricule() {
        return auteurMatricule;
    }

    public void setAuteurMatricule(String auteurMatricule) {
        this.auteurMatricule = auteurMatricule;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }
}
