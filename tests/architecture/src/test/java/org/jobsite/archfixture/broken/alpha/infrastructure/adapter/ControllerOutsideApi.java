package org.jobsite.archfixture.broken.alpha.infrastructure.adapter;

import org.springframework.web.bind.annotation.RestController;

/** R17: @RestController only in api (and no class-level mapping). */
@RestController
public class ControllerOutsideApi {}
