package org.openmrs.module.bahmniemrapi.encountertransaction.impl;

import org.bahmni.module.bahmnicommons.api.visitlocation.BahmniVisitLocationService;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.openmrs.Concept;
import org.openmrs.Encounter;
import org.openmrs.Location;
import org.openmrs.Obs;
import org.openmrs.Patient;
import org.openmrs.Provider;
import org.openmrs.Visit;
import org.openmrs.api.EncounterService;
import org.openmrs.api.LocationService;
import org.openmrs.api.ProviderService;
import org.openmrs.api.VisitService;
import org.openmrs.module.bahmniemrapi.encountertransaction.contract.BahmniEncounterTransaction;
import org.openmrs.module.bahmniemrapi.encountertransaction.contract.BahmniObservation;
import org.openmrs.module.bahmniemrapi.encountertransaction.exception.FormObsConflictException;
import org.openmrs.module.emrapi.encounter.EncounterParameters;
import org.openmrs.module.emrapi.encounter.domain.EncounterTransaction;
import org.openmrs.module.emrapi.encounter.matcher.BaseEncounterMatcher;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Matchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyZeroInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.MockitoAnnotations.initMocks;

/**
 * A form saved for the first time from two tabs sends no encounter uuid in either request. The second one must still be
 * checked against the encounter the first one created, which the save finds through the session matcher.
 */
public class BahmniEncounterTransactionServiceImplFormObsConflictTest {

    private static final String NAMESPACE = "Bahmni";

    @Mock
    private EncounterService encounterService;
    @Mock
    private VisitService visitService;
    @Mock
    private LocationService locationService;
    @Mock
    private ProviderService providerService;
    @Mock
    private BaseEncounterMatcher encounterSessionMatcher;
    @Mock
    private BahmniVisitLocationService bahmniVisitLocationService;

    private BahmniEncounterTransactionServiceImpl service;
    private final Patient patient = new Patient();
    private final Visit visit = new Visit();

    @Before
    public void setUp() {
        initMocks(this);
        service = new BahmniEncounterTransactionServiceImpl(encounterService, null, null, null, null, null, visitService,
                null, locationService, providerService, encounterSessionMatcher, bahmniVisitLocationService, null);
        visit.setUuid("visit-uuid");
        when(visitService.getVisitByUuid("visit-uuid")).thenReturn(visit);
    }

    @Test
    public void shouldRejectAFirstSaveWhoseFieldIsAlreadyHeldByTheSessionEncounter() {
        when(encounterSessionMatcher.findEncounter(any(Visit.class), any(EncounterParameters.class)))
                .thenReturn(encounterHolding("Form.1/1-0", "c1"));

        try {
            service.verifyNoFormObsConflictWithSessionEncounter(transaction(null, "visit-uuid", newObs("Form.1/1-0", "c1")), patient);
            fail("expected a conflict");
        } catch (FormObsConflictException e) {
            assertEquals(Collections.singletonList("Form.1/1-0"), e.getConflictingFieldPaths());
        }
    }

    @Test
    public void shouldAllowAFirstSaveWhenThereIsNoSessionEncounter() {
        when(encounterSessionMatcher.findEncounter(any(Visit.class), any(EncounterParameters.class))).thenReturn(null);

        service.verifyNoFormObsConflictWithSessionEncounter(transaction(null, "visit-uuid", newObs("Form.1/1-0", "c1")), patient);
    }

    @Test
    public void shouldAllowAFirstSaveForAFieldTheSessionEncounterDoesNotHold() {
        when(encounterSessionMatcher.findEncounter(any(Visit.class), any(EncounterParameters.class)))
                .thenReturn(encounterHolding("Form.1/1-0", "c1"));

        service.verifyNoFormObsConflictWithSessionEncounter(transaction(null, "visit-uuid", newObs("Form.1/2-0", "c1")), patient);
    }

    @Test
    public void shouldNotLookForASessionEncounterWhenTheRequestNamesOne() {
        service.verifyNoFormObsConflictWithSessionEncounter(transaction("encounter-uuid", "visit-uuid", newObs("Form.1/1-0", "c1")), patient);

        verifyZeroInteractions(encounterSessionMatcher);
    }

    @Test
    public void shouldNotLookForASessionEncounterWhenThereAreNoFormObservations() {
        service.verifyNoFormObsConflictWithSessionEncounter(transaction(null, "visit-uuid", newObs(null, "c1")), patient);

        verifyZeroInteractions(encounterSessionMatcher);
    }

    @Test
    public void shouldUseTheActiveVisitAtTheVisitLocationWhenTheRequestNamesNoVisit() {
        Visit elsewhere = visitAt("other-location");
        Visit here = visitAt("visit-location");
        when(visitService.getActiveVisitsByPatient(patient)).thenReturn(Arrays.asList(elsewhere, here));
        when(bahmniVisitLocationService.getVisitLocationUuid("login-location")).thenReturn("visit-location");
        when(encounterSessionMatcher.findEncounter(any(Visit.class), any(EncounterParameters.class))).thenReturn(null);

        service.verifyNoFormObsConflictWithSessionEncounter(transaction(null, null, newObs("Form.1/1-0", "c1")), patient);

        verify(encounterSessionMatcher).findEncounter(org.mockito.Matchers.same(here), any(EncounterParameters.class));
    }

    @Test
    public void shouldNotCheckAnythingWhenThePatientHasNoActiveVisit() {
        when(visitService.getActiveVisitsByPatient(patient)).thenReturn(Collections.<Visit>emptyList());

        service.verifyNoFormObsConflictWithSessionEncounter(transaction(null, null, newObs("Form.1/1-0", "c1")), patient);

        verify(encounterSessionMatcher, never()).findEncounter(any(Visit.class), any(EncounterParameters.class));
    }

    @Test
    public void shouldMatchOnTheProvidersEncounterTypeAndLocationOfTheRequest() {
        Provider provider = new Provider();
        provider.setUuid("provider-uuid");
        when(providerService.getProviderByUuid("provider-uuid")).thenReturn(provider);
        when(encounterSessionMatcher.findEncounter(any(Visit.class), any(EncounterParameters.class))).thenReturn(null);

        BahmniEncounterTransaction transaction = transaction(null, "visit-uuid", newObs("Form.1/1-0", "c1"));
        EncounterTransaction.Provider requestProvider = new EncounterTransaction.Provider();
        requestProvider.setUuid("provider-uuid");
        transaction.setProviders(new HashSet<>(Collections.singletonList(requestProvider)));
        service.verifyNoFormObsConflictWithSessionEncounter(transaction, patient);

        ArgumentCaptor<EncounterParameters> captured = ArgumentCaptor.forClass(EncounterParameters.class);
        verify(encounterSessionMatcher).findEncounter(any(Visit.class), captured.capture());
        assertTrue(captured.getValue().getProviders().contains(provider));
        assertEquals(patient, captured.getValue().getPatient());
        verify(encounterService).getEncounterTypeByUuid("type-uuid");
        verify(locationService).getLocationByUuid("login-location");
    }

    @Test
    public void shouldLeaveItToTheSaveWhenTheMatcherCannotDecide() {
        when(encounterSessionMatcher.findEncounter(any(Visit.class), any(EncounterParameters.class)))
                .thenThrow(new RuntimeException("More than one encounter matches the criteria"));

        service.verifyNoFormObsConflictWithSessionEncounter(transaction(null, "visit-uuid", newObs("Form.1/1-0", "c1")), patient);
    }

    private Visit visitAt(String locationUuid) {
        Visit visit = new Visit();
        Location location = new Location();
        location.setUuid(locationUuid);
        visit.setLocation(location);
        return visit;
    }

    private Encounter encounterHolding(String formFieldPath, String conceptUuid) {
        Encounter encounter = new Encounter();
        encounter.setPatient(new Patient());
        Concept concept = new Concept();
        concept.setUuid(conceptUuid);
        Obs obs = new Obs();
        obs.setUuid("existing-" + formFieldPath);
        obs.setConcept(concept);
        obs.setFormField(NAMESPACE, formFieldPath);
        encounter.addObs(obs);
        return encounter;
    }

    private BahmniObservation newObs(String formFieldPath, String conceptUuid) {
        EncounterTransaction.Concept concept = new EncounterTransaction.Concept();
        concept.setUuid(conceptUuid);
        BahmniObservation observation = new BahmniObservation();
        observation.setUuid("incoming-" + formFieldPath);
        observation.setConcept(concept);
        observation.setFormNamespace(NAMESPACE);
        observation.setFormFieldPath(formFieldPath);
        return observation;
    }

    private BahmniEncounterTransaction transaction(String encounterUuid, String visitUuid, BahmniObservation... observations) {
        BahmniEncounterTransaction transaction = new BahmniEncounterTransaction();
        transaction.setEncounterUuid(encounterUuid);
        transaction.setVisitUuid(visitUuid);
        transaction.setLocationUuid("login-location");
        transaction.setEncounterTypeUuid("type-uuid");
        transaction.setObservations(Arrays.asList(observations));
        return transaction;
    }
}
