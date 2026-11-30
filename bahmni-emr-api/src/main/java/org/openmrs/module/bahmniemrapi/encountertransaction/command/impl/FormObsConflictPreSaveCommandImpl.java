package org.openmrs.module.bahmniemrapi.encountertransaction.command.impl;

import org.apache.commons.lang3.StringUtils;
import org.openmrs.Encounter;
import org.openmrs.api.EncounterService;
import org.openmrs.module.bahmniemrapi.encountertransaction.command.EncounterDataPreSaveCommand;
import org.openmrs.module.bahmniemrapi.encountertransaction.contract.BahmniEncounterTransaction;
import org.openmrs.module.bahmniemrapi.encountertransaction.validator.FormObsConflictChecker;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Runs {@link FormObsConflictChecker} for a save that names its encounter. A save that does not name one is checked
 * in BahmniEncounterTransactionServiceImpl, once the encounter it will use can be determined.
 */
@Component
public class FormObsConflictPreSaveCommandImpl implements EncounterDataPreSaveCommand {

    private final EncounterService encounterService;

    @Autowired
    public FormObsConflictPreSaveCommandImpl(EncounterService encounterService) {
        this.encounterService = encounterService;
    }

    @Override
    public BahmniEncounterTransaction update(BahmniEncounterTransaction bahmniEncounterTransaction) {
        String encounterUuid = bahmniEncounterTransaction.getEncounterUuid();
        Encounter encounter = StringUtils.isBlank(encounterUuid) ? null : encounterService.getEncounterByUuid(encounterUuid);
        FormObsConflictChecker.verify(bahmniEncounterTransaction, encounter);
        return bahmniEncounterTransaction;
    }

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) throws BeansException {
        return bean;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        return bean;
    }
}
