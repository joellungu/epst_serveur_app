package org.epst.models.document_scolaire.documents;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;

@Entity
public class TarifDocument extends PanacheEntity {
    @Column(unique = true)
    public String typeDocument;
    public double prix;

    public String getTypeDocument() { return typeDocument; }
    public void setTypeDocument(String typeDocument) { this.typeDocument = typeDocument; }
    public double getPrix() { return prix; }
    public void setPrix(double prix) { this.prix = prix; }
}
