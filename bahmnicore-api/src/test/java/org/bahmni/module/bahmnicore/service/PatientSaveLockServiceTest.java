package org.bahmni.module.bahmnicore.service;

import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.query.NativeQuery;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collections;

import static org.junit.Assert.assertTrue;
import static org.mockito.Matchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class PatientSaveLockServiceTest {

    private Session session;
    private NativeQuery query;
    private PatientSaveLockService service;

    @Before
    @SuppressWarnings("unchecked")
    public void setUp() {
        SessionFactory sessionFactory = mock(SessionFactory.class);
        session = mock(Session.class);
        query = mock(NativeQuery.class);
        when(sessionFactory.getCurrentSession()).thenReturn(session);
        when(session.createSQLQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), org.mockito.Matchers.any())).thenReturn(query);
        when(query.list()).thenReturn(Collections.emptyList());
        service = new PatientSaveLockService(sessionFactory);
    }

    @Test
    public void shouldTakeAWriteLockOnThePatientsPersonRow() {
        service.lock("patient-1");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(session).createSQLQuery(sql.capture());
        assertTrue(sql.getValue().contains("FROM person p WHERE p.uuid = :patientUuid FOR UPDATE"));
        verify(query).setParameter("patientUuid", "patient-1");
        verify(query).list();
    }

    @Test
    public void shouldDoNothingWhenThereIsNoPatientUuid() {
        service.lock(null);
        service.lock(" ");

        verify(session, never()).createSQLQuery(anyString());
    }
}
