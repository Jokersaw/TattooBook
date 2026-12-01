package ru.tattoobook;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
@Controller
class Pages {
    @GetMapping({"/masters/{id}","/masters/{id}/booking","/booking/result","/staff/login","/staff/appointments","/staff/schedule","/staff/appointments/{id}/decision","/staff/appointments/{id}/complete","/admin/masters","/admin/masters/form","/admin/masters/{id}/portfolio","/admin/schedule","/admin/appointments","/admin/appointments/{id}/reschedule"}) String page(){return "forward:/index.html";}
}
