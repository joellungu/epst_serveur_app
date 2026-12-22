package org.epst.models.Diplome;

import com.fasterxml.jackson.annotation.JsonIgnore;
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
    // Procuration obligatoire lorsque la demande est deposee par un tiers (photo ou PDF)
    @JsonIgnore
    public byte[] procuration;
    public String procurationExt;
    public String procurationNom;

    @JsonIgnore
    public byte[] getProcuration() { return procuration; }
    public void setProcuration(byte[] procuration) { this.procuration = procuration; }
    public String getProcurationExt() { return procurationExt; }
    public void setProcurationExt(String procurationExt) { this.procurationExt = procurationExt; }
    public String getProcurationNom() { return procurationNom; }
    public void setProcurationNom(String procurationNom) { this.procurationNom = procurationNom; }
    public boolean isHasProcuration() {
        return procuration != null && procuration.length > 0;
    }
}
