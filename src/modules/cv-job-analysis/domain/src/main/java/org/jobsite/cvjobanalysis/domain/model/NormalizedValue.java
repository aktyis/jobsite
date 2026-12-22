package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** What an extracted field was normalized to (Phase 1: skills only). */
public sealed interface NormalizedValue extends ValueObject permits NormalizedSkill {}
