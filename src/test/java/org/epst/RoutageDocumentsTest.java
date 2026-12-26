package org.epst;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.epst.controlleurs.DocumentScolaireController;
import org.jboss.resteasy.core.ResourceMethodInvoker;
import org.jboss.resteasy.mock.MockDispatcherFactory;
import org.jboss.resteasy.mock.MockHttpRequest;
import org.jboss.resteasy.spi.Dispatcher;
import org.junit.jupiter.api.Test;

/** Vers quelle méthode chaque adresse est dirigée, sans base de données. */
class RoutageDocumentsTest {

    private static String methodePour(String chemin) throws Exception {
        Dispatcher dispatcher = MockDispatcherFactory.createDispatcher();
        dispatcher.getRegistry().addSingletonResource(new DocumentScolaireController());
        ResourceMethodInvoker route = (ResourceMethodInvoker) dispatcher.getRegistry()
                .getResourceInvoker(MockHttpRequest.get("/documentscolaire/" + chemin));
        return route.getMethod().getName();
    }

    @Test
    void lesTarifsEtLesTypesNeSontPasPrisPourUnNumeroDeDemande() throws Exception {
        assertEquals("getTarifsDocuments", methodePour("tarifs"));
        assertEquals("getTypesDocuments", methodePour("types"));
    }

    @Test
    void unNumeroDeDemandeResteReconnu() throws Exception {
        assertEquals("getOne", methodePour("12"));
    }
}
