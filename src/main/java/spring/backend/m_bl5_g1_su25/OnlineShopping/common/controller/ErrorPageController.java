package spring.backend.m_bl5_g1_su25.OnlineShopping.common.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class ErrorPageController {

    @GetMapping("/")
    public String rootRedirect() {
        return "redirect:/guest";
    }

    @RequestMapping("/error/403")
    public String forbidden() {
        return "error/403";
    }

    @RequestMapping("/error/404")
    public String notFound() {
        return "error/404";
    }

    @RequestMapping("/error/500")
    public String internalError() {
        return "error/500";
    }
}
