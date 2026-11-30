package org.bahmni.module.bahmnicore.web.v1_0.controller;

import org.bahmni.module.bahmnicore.service.PatientSaveLockService;
import org.bahmni.module.bahmnicore.web.v1_0.VisitClosedException;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.openmrs.Encounter;
import org.openmrs.Visit;
import org.openmrs.api.EncounterService;
import org.openmrs.api.OrderEntryException;
import org.openmrs.module.bahmniemrapi.encountertransaction.contract.BahmniEncounterSearchParameters;
import org.openmrs.module.bahmniemrapi.encountertransaction.contract.BahmniEncounterTransaction;
import org.openmrs.module.bahmniemrapi.encountertransaction.contract.BahmniObservation;
import org.openmrs.module.bahmniemrapi.encountertransaction.exception.FormObsConflictException;
import org.openmrs.module.bahmniemrapi.encountertransaction.mapper.BahmniEncounterTransactionMapper;
import org.openmrs.module.bahmniemrapi.encountertransaction.service.BahmniEncounterTransactionService;
import org.openmrs.module.emrapi.encounter.EmrEncounterService;
import org.openmrs.module.emrapi.encounter.domain.EncounterTransaction;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.Matchers.any;
import static org.mockito.Matchers.anyBoolean;
import static org.mockito.Matchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class BahmniEncounterControllerTest {
    @Mock
    private EmrEncounterService emrEncounterService;
    @Mock
    private BahmniEncounterTransactionMapper bahmniEncounterTransactionMapper;
    @Mock
    private BahmniEncounterTransactionService bahmniEncounterTransactionService;

    @Mock
    private EncounterService encounterService;
    private BahmniEncounterController bahmniEncounterController;

    @Before
    public void setUp() throws Exception {
        MockitoAnnotations.initMocks(this);
    }

    @Test
    public void returnsMultipleEncounterTransactionsIfExists() throws Exception {
        EncounterTransaction et1 = new EncounterTransaction();
        et1.setEncounterUuid("et1");

        BahmniEncounterSearchParameters encounterSearchParameters = new BahmniEncounterSearchParameters();
        encounterSearchParameters.setIncludeAll(false);

        when(bahmniEncounterTransactionService.find(encounterSearchParameters)).thenReturn(et1);
        when(bahmniEncounterTransactionMapper.map(et1, false)).thenReturn(new BahmniEncounterTransaction(et1));

        bahmniEncounterController = new BahmniEncounterController(null, emrEncounterService, null, bahmniEncounterTransactionService, bahmniEncounterTransactionMapper);

        BahmniEncounterTransaction bahmniEncounterTransaction = bahmniEncounterController.find(encounterSearchParameters);

        assertEquals(et1.getEncounterUuid(), bahmniEncounterTransaction.getEncounterUuid());
    }

    @Test
    public void shouldReturnEmptyEncounterTransactionIfThereAreNoEncountersExists() throws Exception {
        BahmniEncounterSearchParameters encounterSearchParameters = new BahmniEncounterSearchParameters();
        encounterSearchParameters.setIncludeAll(false);

        when(emrEncounterService.find(encounterSearchParameters)).thenReturn(null);
        when(bahmniEncounterTransactionMapper.map(any(EncounterTransaction.class), anyBoolean())).thenReturn(new BahmniEncounterTransaction(new EncounterTransaction()));

        bahmniEncounterController = new BahmniEncounterController(null, emrEncounterService, null, bahmniEncounterTransactionService, bahmniEncounterTransactionMapper);
        BahmniEncounterTransaction bahmniEncounterTransactions = bahmniEncounterController.find(encounterSearchParameters);

        assertNull(bahmniEncounterTransactions.getEncounterUuid());
    }

    @Test(expected=VisitClosedException.class)
    public void shouldThrowVisitClosedExceptionIfEncounterVisitIsClosed() throws Exception{
        DateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        Visit visit = new Visit();
        visit.setId(123);
        visit.setStopDatetime(format.parse("2016-03-08 12:46:46"));

        Encounter encounter = new Encounter();
        encounter.setId(321);
        encounter.setUuid("410491d2-b617-42ad-bf0f-de2fc9b42998");
        encounter.setVisit(visit);

        bahmniEncounterController = new BahmniEncounterController(encounterService, emrEncounterService, null, bahmniEncounterTransactionService, bahmniEncounterTransactionMapper);

        when(encounterService.getEncounterByUuid("410491d2-b617-42ad-bf0f-de2fc9b42998")).thenReturn(encounter);

        bahmniEncounterController.delete("410491d2-b617-42ad-bf0f-de2fc9b42998","Undo Discharge");
    }
    @Test
    public void shouldThrowBadRequestStatusCodeForOrderEntryException() throws Exception{
        bahmniEncounterController = new BahmniEncounterController(encounterService, emrEncounterService, null, bahmniEncounterTransactionService, bahmniEncounterTransactionMapper);

        OrderEntryException mockException = new OrderEntryException("Order.cannot.have.more.than.one");

        ResponseEntity<Object> response = bahmniEncounterController.handleOrderEntryException(mockException);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());

        Map<String, Object> responseBody = (Map<String, Object>) response.getBody();
        Map<String, String> errorBody = (Map<String, String>) responseBody.get("error");

        assertEquals("[Order.cannot.have.more.than.one]", errorBody.get("message"));
    }

    @Test
    public void shouldReturnConflictWithCodeAndFieldPathsForFormObsConflict() throws Exception {
        bahmniEncounterController = new BahmniEncounterController(encounterService, emrEncounterService, null, bahmniEncounterTransactionService, bahmniEncounterTransactionMapper);

        FormObsConflictException exception = new FormObsConflictException(java.util.Arrays.asList("Form.1/1-0", "Form.1/2-0"));

        ResponseEntity<Object> response = bahmniEncounterController.handleFormObsConflictException(exception);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        Map<String, Object> responseBody = (Map<String, Object>) response.getBody();
        Map<String, Object> errorBody = (Map<String, Object>) responseBody.get("error");
        assertEquals("FORM_OBS_CONFLICT", errorBody.get("code"));
        assertEquals(java.util.Arrays.asList("Form.1/1-0", "Form.1/2-0"), errorBody.get("conflictingFieldPaths"));
        assertEquals(exception.getMessage(), errorBody.get("message"));
    }

    @Test
    public void shouldLockThePatientBeforeSavingFormObservations() throws Exception {
        PatientSaveLockService lockService = controllerWithLockService();
        BahmniEncounterTransaction transaction = transaction("patient-1", formObservation("Form.1/1-0"));
        when(bahmniEncounterTransactionService.save(transaction)).thenReturn(transaction);

        bahmniEncounterController.update(transaction);

        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(lockService, bahmniEncounterTransactionService);
        inOrder.verify(lockService).lock("patient-1");
        inOrder.verify(bahmniEncounterTransactionService).save(transaction);
    }

    @Test
    public void shouldLockWhenOnlyAGroupMemberIsAFormObservation() throws Exception {
        PatientSaveLockService lockService = controllerWithLockService();
        BahmniObservation group = new BahmniObservation();
        group.setGroupMembers(java.util.Collections.singletonList(formObservation("Form.1/1/2-0")));
        BahmniEncounterTransaction transaction = transaction("patient-1", group);
        when(bahmniEncounterTransactionService.save(transaction)).thenReturn(transaction);

        bahmniEncounterController.update(transaction);

        verify(lockService).lock("patient-1");
    }

    @Test
    public void shouldNotLockWhenThereAreNoFormObservations() throws Exception {
        PatientSaveLockService lockService = controllerWithLockService();
        BahmniEncounterTransaction transaction = transaction("patient-1", new BahmniObservation());
        when(bahmniEncounterTransactionService.save(transaction)).thenReturn(transaction);

        bahmniEncounterController.update(transaction);

        verify(lockService, never()).lock(anyString());
    }

    @Test
    public void shouldNotLockWithoutAPatientUuid() throws Exception {
        PatientSaveLockService lockService = controllerWithLockService();
        BahmniEncounterTransaction transaction = transaction(null, formObservation("Form.1/1-0"));
        when(bahmniEncounterTransactionService.save(transaction)).thenReturn(transaction);

        bahmniEncounterController.update(transaction);

        verify(lockService, never()).lock(anyString());
    }

    @Test
    public void shouldStillSaveWithoutALockServiceForBackwardCompatibility() throws Exception {
        bahmniEncounterController = new BahmniEncounterController(encounterService, emrEncounterService, null, bahmniEncounterTransactionService, bahmniEncounterTransactionMapper);
        BahmniEncounterTransaction transaction = transaction("patient-1", formObservation("Form.1/1-0"));
        when(bahmniEncounterTransactionService.save(transaction)).thenReturn(transaction);

        assertEquals(transaction, bahmniEncounterController.update(transaction));
    }

    private PatientSaveLockService controllerWithLockService() {
        PatientSaveLockService lockService = org.mockito.Mockito.mock(PatientSaveLockService.class);
        bahmniEncounterController = new BahmniEncounterController(encounterService, emrEncounterService, null, bahmniEncounterTransactionService, bahmniEncounterTransactionMapper);
        bahmniEncounterController.setPatientSaveLockService(lockService);
        return lockService;
    }

    private BahmniObservation formObservation(String formFieldPath) {
        BahmniObservation observation = new BahmniObservation();
        observation.setFormFieldPath(formFieldPath);
        return observation;
    }

    private BahmniEncounterTransaction transaction(String patientUuid, BahmniObservation... observations) {
        BahmniEncounterTransaction transaction = new BahmniEncounterTransaction();
        transaction.setPatientUuid(patientUuid);
        transaction.setObservations(java.util.Arrays.asList(observations));
        return transaction;
    }

}
