package org.openmrs.module.bahmniemrapi.encountertransaction.validator;

import org.apache.commons.lang3.StringUtils;
import org.openmrs.Encounter;
import org.openmrs.Obs;
import org.openmrs.module.bahmniemrapi.encountertransaction.contract.BahmniEncounterTransaction;
import org.openmrs.module.bahmniemrapi.encountertransaction.contract.BahmniObservation;
import org.openmrs.module.bahmniemrapi.encountertransaction.exception.FormObsConflictException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Obs on an existing encounter are matched by uuid only. A form2 observation that arrives without a uuid the encounter
 * knows about is therefore always inserted, even when the encounter already holds that field. This happens when a
 * client saves from stale form state (another tab saved first) or resubmits a payload.
 *
 * Rejects such a save instead of creating a second copy of the same formNamespace/formFieldPath/concept, unless the
 * payload accounts for the obs that already holds the field (multi-select fields send every selection together).
 * It also rejects a payload that carries the same obs uuid twice, which would fail on obs_uuid_index.
 * The field check applies to obs that carry a form field path and needs the encounter the save will write to.
 */
public final class FormObsConflictChecker {

    private FormObsConflictChecker() {
    }

    /**
     * @param encounter the encounter the save will write to, or null when there is none yet (only the checks that
     *                  need no encounter run then)
     * @throws FormObsConflictException when the payload cannot be saved without duplicating form observations
     */
    public static void verify(BahmniEncounterTransaction transaction, Encounter encounter) {
        Collection<BahmniObservation> incoming = transaction.getObservations();
        if (incoming == null) {
            return;
        }

        Set<String> conflicts = new LinkedHashSet<>();
        Set<String> uuidsInPayload = new HashSet<>();
        Set<String> voidedInPayload = new HashSet<>();
        // The same obs uuid twice in one payload would be inserted twice and fail on obs_uuid_index.
        collectPayloadUuids(incoming, uuidsInPayload, voidedInPayload, conflicts);

        if (encounter != null) {
            Set<String> existingUuids = new HashSet<>();
            Set<String> heldFields = new HashSet<>();
            collectExisting(encounter.getObsAtTopLevel(false), false, uuidsInPayload, voidedInPayload, existingUuids, heldFields);
            if (!heldFields.isEmpty()) {
                findConflicts(incoming, existingUuids, heldFields, conflicts);
            }
        }

        if (!conflicts.isEmpty()) {
            throw new FormObsConflictException(new ArrayList<>(conflicts));
        }
    }

    public static boolean hasFormObservations(Collection<BahmniObservation> observations) {
        if (observations == null) {
            return false;
        }
        for (BahmniObservation observation : observations) {
            if (StringUtils.isNotBlank(observation.getFormFieldPath()) || hasFormObservations(observation.getGroupMembers())) {
                return true;
            }
        }
        return false;
    }

    private static void collectPayloadUuids(Collection<BahmniObservation> observations, Set<String> uuids, Set<String> voidedUuids,
                                            Set<String> conflicts) {
        if (observations == null) {
            return;
        }
        for (BahmniObservation observation : observations) {
            if (StringUtils.isNotBlank(observation.getUuid())) {
                if (!uuids.add(observation.getUuid())) {
                    conflicts.add(StringUtils.defaultIfBlank(observation.getFormFieldPath(), observation.getUuid()));
                }
                if (observation.getVoided()) {
                    voidedUuids.add(observation.getUuid());
                }
            }
            collectPayloadUuids(observation.getGroupMembers(), uuids, voidedUuids, conflicts);
        }
    }

    /**
     * Collects the uuids of the encounter's active obs, and the fields they hold. A field only counts as held when the
     * payload does not account for the obs holding it: neither by sending its uuid (an edit, a voiding, or the existing
     * selections of a multi-select field) nor through a parent group that the same payload voids.
     */
    private static void collectExisting(Collection<Obs> observations, boolean parentVoidedInPayload, Set<String> uuidsInPayload,
                                        Set<String> voidedInPayload, Set<String> uuids, Set<String> heldFields) {
        if (observations == null) {
            return;
        }
        for (Obs obs : observations) {
            if (obs.getVoided()) {
                continue;
            }
            uuids.add(obs.getUuid());
            boolean accountedFor = parentVoidedInPayload || uuidsInPayload.contains(obs.getUuid());
            if (!accountedFor && StringUtils.isNotBlank(obs.getFormFieldPath()) && obs.getConcept() != null) {
                heldFields.add(fieldId(obs.getFormFieldNamespace(), obs.getFormFieldPath(), obs.getConcept().getUuid()));
            }
            collectExisting(obs.getGroupMembers(false), parentVoidedInPayload || voidedInPayload.contains(obs.getUuid()),
                    uuidsInPayload, voidedInPayload, uuids, heldFields);
        }
    }

    private static void findConflicts(Collection<BahmniObservation> observations, Set<String> existingUuids,
                                      Set<String> heldFields, Set<String> conflicts) {
        if (observations == null) {
            return;
        }
        for (BahmniObservation observation : observations) {
            if (observation.getVoided()) {
                continue;
            }
            boolean knownToEncounter = StringUtils.isNotBlank(observation.getUuid()) && existingUuids.contains(observation.getUuid());
            if (!knownToEncounter && StringUtils.isNotBlank(observation.getFormFieldPath())
                    && heldFields.contains(fieldId(observation.getFormNamespace(), observation.getFormFieldPath(), observation.getConceptUuid()))) {
                conflicts.add(observation.getFormFieldPath());
            }
            findConflicts(observation.getGroupMembers(), existingUuids, heldFields, conflicts);
        }
    }

    private static String fieldId(String namespace, String fieldPath, String conceptUuid) {
        return StringUtils.defaultString(namespace) + "|" + fieldPath + "|" + StringUtils.defaultString(conceptUuid);
    }
}
