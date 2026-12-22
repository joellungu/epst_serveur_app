package org.epst.beans;

import io.quarkus.hibernate.orm.panache.PanacheEntity;
import jakarta.persistence.Entity;

/**
 * Thematiques de plaintes MGP configurables par le superviseur.
 * L'ordre (0, 1, 2, ...) correspond a la valeur id_tiquet envoyee par le mobile.
 */
@Entity
public class ThematiquePlainte extends PanacheEntity {
    public String libelle;
    public int ordre;

    public ThematiquePlainte() {}

    public ThematiquePlainte(String libelle, int ordre) {
        this.libelle = libelle;
        this.ordre = ordre;
    }

    public String getLibelle() { return libelle; }
    public int getOrdre() { return ordre; }
}
