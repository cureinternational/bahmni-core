package org.bahmni.module.bahmnicore.service;

import org.apache.commons.lang3.StringUtils;
import org.hibernate.SessionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Makes saves of one patient's form observations wait for each other.
 *
 * The duplicate check reads the encounter and the save writes afterwards. When two requests overlap, both read first
 * and both go ahead, so a field is saved twice and a first save can even create two encounters.
 *
 * This takes a row lock on the patient's person row, held until the transaction ends. The second request then runs
 * its check after the first has committed.
 *
 * It must be the first statement of the transaction. A locking read does not fix a read snapshot, so everything read
 * afterwards includes what the earlier request committed.
 */
@Service
public class PatientSaveLockService {

    private static final String LOCK_PERSON_ROW = "SELECT p.person_id FROM person p WHERE p.uuid = :patientUuid FOR UPDATE";

    private SessionFactory sessionFactory;

    public PatientSaveLockService() {
    }

    @Autowired
    public PatientSaveLockService(SessionFactory sessionFactory) {
        this.sessionFactory = sessionFactory;
    }

    public void lock(String patientUuid) {
        if (StringUtils.isBlank(patientUuid)) {
            return;
        }
        sessionFactory.getCurrentSession().createSQLQuery(LOCK_PERSON_ROW).setParameter("patientUuid", patientUuid).list();
    }
}
