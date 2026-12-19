package org.epst.beans;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;

/**
 * Journal des actions effectuees sur les plaintes MGP.
 * Permet les statistiques par agent et les rapports mensuels.
 */
@Entity
public class PlainteAction extends PanacheEntity {
    public Long plainteId;
    public String reference;
    public String thematique;
    public String action;
    public int statutAvant;
    public int statutApres;
    public String auteur;
    public String auteurMatricule;
    public int roleAuteur;
    public String date;
    @Lob
    public String note;

    public Long getPlainteId() { return plainteId; }
    public String getReference() { return reference; }
    public String getThematique() { return thematique; }
    public String getAction() { return action; }
    public int getStatutAvant() { return statutAvant; }
    public int getStatutApres() { return statutApres; }
    public String getAuteur() { return auteur; }
    public String getAuteurMatricule() { return auteurMatricule; }
    public int getRoleAuteur() { return roleAuteur; }
    public String getDate() { return date; }
    public String getNote() { return note; }
}
