package org.epst.models.document_scolaire.documents;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.quarkus.hibernate.orm.panache.PanacheEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Lob;
import jakarta.persistence.Transient;
import java.time.LocalDate;
import java.util.Map;

@Entity
public class Document extends PanacheEntity {
    //Long id;
    public String nom;
    public String postnom;
    public String prenom;
    public String sexe;
    public String lieuNaissance;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    public LocalDate dateNaissance;
    public String telephone;
    public String nompere;
    public String nommere;
    public String adresse;
    public String provinceOrigine;
    public byte[] photo;
    public String ext1;
    public String ecole;
    public String provinceEcole;
    public String provinceEducationnel;
    public String option;
    public String annee;
    public String datedemande;
    public int documenrDemandecode;
    public String documenrDemande;
    public String matricule;
    public String type;

    @Lob
    public String raison;
    public int valider;
    public String reference;
    public String validerPar;
    public String validerParMatricule;
    public String dateValidation;
    @Column(unique = true)
    public String publicToken;
    public String numeroDocument;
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

    /** Résultats d'archive joints à la volée pour les rendus HTML/PDF. */
    @Transient
    public Map<String, String> resultatChamps;
    @Transient
    public String resultatPourcentage;
    @Transient
    public String resultatMention;

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    public String getDatedemande() {
        return datedemande;
    }

    public void setDatedemande(String datedemande) {
        this.datedemande = datedemande;
    }

    public String getRaison() {
        return raison;
    }

    public void setRaison(String raison) {
        this.raison = raison;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getPostnom() {
        return postnom;
    }

    public void setPostnom(String postnom) {
        this.postnom = postnom;
    }

    public String getPrenom() {
        return prenom;
    }

    public void setPrenom(String prenom) {
        this.prenom = prenom;
    }

    public String getSexe() {
        return sexe;
    }

    public void setSexe(String sexe) {
        this.sexe = sexe;
    }

    public String getLieuNaissance() {
        return lieuNaissance;
    }

    public void setLieuNaissance(String lieuNaissance) {
        this.lieuNaissance = lieuNaissance;
    }

    public LocalDate getDateNaissance() {
        return dateNaissance;
    }

    public void setDateNaissance(LocalDate dateNaissance) {
        this.dateNaissance = dateNaissance;
    }

    public String getTelephone() {
        return telephone;
    }

    public void setTelephone(String telephone) {
        this.telephone = telephone;
    }

    public String getNompere() {
        return nompere;
    }

    public void setNompere(String nompere) {
        this.nompere = nompere;
    }

    public String getNommere() {
        return nommere;
    }

    public void setNommere(String nommere) {
        this.nommere = nommere;
    }

    public String getAdresse() {
        return adresse;
    }

    public void setAdresse(String adresse) {
        this.adresse = adresse;
    }

    public String getProvinceOrigine() {
        return provinceOrigine;
    }

    public void setProvinceOrigine(String provinceOrigine) {
        this.provinceOrigine = provinceOrigine;
    }

    public byte[] getPhoto() {
        return photo;
    }

    public void setPhoto(byte[] photo) {
        this.photo = photo;
    }

    public String getExt1() {
        return ext1;
    }

    public void setExt1(String ext1) {
        this.ext1 = ext1;
    }

    public String getEcole() {
        return ecole;
    }

    public void setEcole(String ecole) {
        this.ecole = ecole;
    }

    public String getProvinceEcole() {
        return provinceEcole;
    }

    public void setProvinceEcole(String provinceEcole) {
        this.provinceEcole = provinceEcole;
    }

    public String getProvinceEducationnel() {
        return provinceEducationnel;
    }

    public void setProvinceEducationnel(String provinceEducationnel) {
        this.provinceEducationnel = provinceEducationnel;
    }

    public String getOption() {
        return option;
    }

    public void setOption(String option) {
        this.option = option;
    }

    public String getAnnee() {
        return annee;
    }

    public void setAnnee(String annee) {
        this.annee = annee;
    }

    public int getDocumenrDemandecode() {
        return documenrDemandecode;
    }

    public void setDocumenrDemandecode(int documenrDemandecode) {
        this.documenrDemandecode = documenrDemandecode;
    }

    public String getDocumenrDemande() {
        return documenrDemande;
    }

    public void setDocumenrDemande(String documenrDemande) {
        this.documenrDemande = documenrDemande;
    }

    public int getValider() {
        return valider;
    }

    public void setValider(int valider) {
        this.valider = valider;
    }

    public String getValiderPar() {
        return validerPar;
    }

    public void setValiderPar(String validerPar) {
        this.validerPar = validerPar;
    }

    public String getValiderParMatricule() {
        return validerParMatricule;
    }

    public void setValiderParMatricule(String validerParMatricule) {
        this.validerParMatricule = validerParMatricule;
    }

    public String getDateValidation() {
        return dateValidation;
    }

    public void setDateValidation(String dateValidation) {
        this.dateValidation = dateValidation;
    }

    public String getPublicToken() {
        return publicToken;
    }

    public void setPublicToken(String publicToken) {
        this.publicToken = publicToken;
    }

    public String getNumeroDocument() {
        return numeroDocument;
    }

    public void setNumeroDocument(String numeroDocument) {
        this.numeroDocument = numeroDocument;
    }

    public String getDemandeurType() { return demandeurType; }
    public void setDemandeurType(String demandeurType) { this.demandeurType = demandeurType; }
    public String getAssistantNom() { return assistantNom; }
    public void setAssistantNom(String assistantNom) { this.assistantNom = assistantNom; }
    public String getAssistantPostnom() { return assistantPostnom; }
    public void setAssistantPostnom(String assistantPostnom) { this.assistantPostnom = assistantPostnom; }
    public String getAssistantPrenom() { return assistantPrenom; }
    public void setAssistantPrenom(String assistantPrenom) { this.assistantPrenom = assistantPrenom; }
    public String getAssistantTelephone() { return assistantTelephone; }
    public void setAssistantTelephone(String assistantTelephone) { this.assistantTelephone = assistantTelephone; }
    public String getAssistantAffinite() { return assistantAffinite; }
    public void setAssistantAffinite(String assistantAffinite) { this.assistantAffinite = assistantAffinite; }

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
