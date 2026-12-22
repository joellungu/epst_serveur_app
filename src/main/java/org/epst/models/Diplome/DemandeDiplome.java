package org.epst.models.Diplome;

import io.quarkus.hibernate.orm.panache.PanacheEntity;

import jakarta.persistence.Entity;

@Entity
public class DemandeDiplome extends PanacheEntity {
    //
    public String matricule;
    public String annee;
    public String dateDemande;
    public int documenrDemandecode;
    public String documenrDemande;
    public String codePaiement;
    public int status;
    // Informations sur le deposant de la demande (lui-meme ou assiste)
    public String demandeurType;
    public String assistantNom;
    public String assistantPostnom;
    public String assistantPrenom;
    public String assistantTelephone;
    public String assistantAffinite;
}
