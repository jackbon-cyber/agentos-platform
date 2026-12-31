// d:\myproject\agentos-platform\agentos-app\src\main\java\com\example\border\agentos\app\web\IdentityStatusController.java
package com.example.border.agentos.app.web;

import com.example.border.agentos.app.security.oidc.IdentityConvergenceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** IdP 收敛状态接口：只报告状态，不改变任何认证行为。 */
@RestController
@RequestMapping("/api/agentos/identity")
public class IdentityStatusController {

  private final IdentityConvergenceService convergenceService;

  public IdentityStatusController(IdentityConvergenceService convergenceService) {
    this.convergenceService = convergenceService;
  }

  /** 当前身份模式与收敛判定。 @return 状态视图 */
  @GetMapping("/status")
  public ResponseEntity<IdentityConvergenceService.IdentityStatus> status() {
    return ResponseEntity.ok(convergenceService.status());
  }
}
