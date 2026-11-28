package uno.advance_team07.player;

import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import uno.advance_team07.auth.AuthService;

@Controller
public class WalletController {

  private final AuthService authService;

  public WalletController(AuthService authService) {
    this.authService = authService;
  }

  @GetMapping("/wallet")
  public String wallet(Principal principal, Model model) {
    if (principal == null) {
      return "redirect:/login";
    }

    model.addAttribute("username", principal.getName());
    model.addAttribute("balance", authService.getBalance(principal.getName()));
    return "wallet";
  }
}
