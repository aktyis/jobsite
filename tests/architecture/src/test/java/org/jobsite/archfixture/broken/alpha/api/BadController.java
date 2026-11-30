package org.jobsite.archfixture.broken.alpha.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** R17: path not under /api/v1/, unsecured handler method. */
@RestController
@RequestMapping("/alphas")
public class BadController {
  @GetMapping
  public String list() {
    return "";
  }
}
