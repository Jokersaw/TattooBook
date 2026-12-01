package ru.tattoobook;
import java.time.*;
import java.util.*;
import java.math.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import static ru.tattoobook.Store.*;
@Service
class Booking {
    final Store s;final Auth auth; final ZoneId zone;
    Booking(Store s,Auth auth,@Value("${tattoo.zone}") String zone){this.s=s;this.auth=auth;this.zone=ZoneId.of(zone);}
    public String zoneId() {
        return zone.getId();
    }
    OffsetDateTime now(){return OffsetDateTime.now(ZoneOffset.UTC);}
    OffsetDateTime day(LocalDate d){return d.atStartOfDay(zone).toOffsetDateTime();}
    void available(long master,OffsetDateTime start,OffsetDateTime end,long exclude){
        if(!start.isAfter(now())||!Rules.onGrid(start,zone)||!s.exists("SELECT 1 FROM masters WHERE id=? AND is_active",master)||!s.exists("SELECT 1 FROM work_intervals WHERE master_id=? AND starts_at<=? AND ends_at>=?",master,start,end)||s.exists("SELECT 1 FROM appointments WHERE master_id=? AND id<>? AND status IN ('CONFIRMED','COMPLETED') AND starts_at<? AND ends_at>?",master,exclude,end,start))throw ApiError.time();
    }
    List<String> slots(long master,LocalDate date){
        if(!s.exists("SELECT 1 FROM masters WHERE id=? AND is_active",master))throw ApiError.absent();
        var start=day(date);var end=day(date.plusDays(1));var work=s.list("SELECT starts_at,ends_at FROM work_intervals WHERE master_id=? AND starts_at<? AND ends_at>?",master,end.plusMinutes(30),start);var busy=s.list("SELECT starts_at,ends_at FROM appointments WHERE master_id=? AND status IN ('CONFIRMED','COMPLETED') AND starts_at<? AND ends_at>?",master,end.plusMinutes(30),start);var result=new ArrayList<String>();
        for(var t=start;t.isBefore(end);t=t.plusMinutes(30)){var a=t;var b=t.plusMinutes(30);if(!a.isAfter(now()))continue;if(work.stream().anyMatch(w->!time(w.get("startsAt")).isAfter(a)&&!time(w.get("endsAt")).isBefore(b))&&busy.stream().noneMatch(w->Rules.overlaps(a,b,time(w.get("startsAt")),time(w.get("endsAt")))))result.add(a.atZoneSameInstant(zone).toOffsetDateTime().toString());}return result;
    }
    @Transactional public Map<String,Object> create(Map<String,Object> b){
        long mid=id(b,"masterId");var start=time(b,"requestedStart");s.lockMaster(mid);available(mid,start,start.plusMinutes(30),0);
        String channel=text(b,"contactChannel",10),contact=text(b,"contactValue",100);if(channel.equals("PHONE"))contact=contact.replaceAll("[ ()-]","");if(!(channel.equals("PHONE")&&contact.matches("\\+[1-9][0-9]{6,14}")||channel.equals("TELEGRAM")&&contact.matches("@[A-Za-z0-9_]+")))throw ApiError.invalid("Проверьте контакт.");
        if(!Boolean.TRUE.equals(b.get("ageDeclared"))||!Boolean.TRUE.equals(b.get("dataConsent")))throw ApiError.invalid("Подтвердите возраст и согласие.");
        long id=s.insert("INSERT INTO appointments(master_id,client_name,contact_channel,contact_value,tattoo_description,tattoo_size,tattoo_location,age_declared,data_consent,requested_start) VALUES (?,?,?,?,?,?,?,true,true,?) RETURNING id",mid,text(b,"clientName",150),channel,contact,text(b,"tattooDescription",10000),text(b,"tattooSize",100),text(b,"tattooLocation",150),start);
        if(b.get("reminder") instanceof Map<?,?> raw){@SuppressWarnings("unchecked") var r=(Map<String,Object>)raw;long lead=id(r,"leadHours");if(!Set.of(1L,2L,3L,24L).contains(lead))throw ApiError.invalid("Выберите срок напоминания.");s.update("INSERT INTO reminders(appointment_id,email,lead_hours) VALUES (?,?,?)",id,email(r,"email"),(int)lead);}
        return Map.of("id",id,"status","PENDING");
    }
    Map<String,Object> detail(long id){var row=s.one("SELECT * FROM appointments WHERE id=?",id);var r=s.list("SELECT email,lead_hours,send_at,status FROM reminders WHERE appointment_id=?",id);row.put("reminder",r.isEmpty()?null:r.getFirst());return row;}
    Map<String,Object> get(long id){var a=auth.current();var row=detail(id);auth.owner(a,id(row,"masterId"));return row;}
    List<Map<String,Object>> list(LocalDate date,String status,Long master){var a=auth.current();if(a.role().equals("MASTER"))master=a.masterId();var sql=new StringBuilder("SELECT id FROM appointments WHERE true");var args=new ArrayList<Object>();if(master!=null){sql.append(" AND master_id=?");args.add(master);}if(date!=null){sql.append(" AND coalesce(starts_at,requested_start)>=? AND coalesce(starts_at,requested_start)<?");args.add(day(date));args.add(day(date.plusDays(1)));}if(status!=null&&!status.isBlank()){if(!Set.of("PENDING","CONFIRMED","REJECTED","CANCELLED","COMPLETED").contains(status))throw ApiError.invalid("Неизвестный статус.");sql.append(" AND status=?");args.add(status);}sql.append(" ORDER BY coalesce(starts_at,requested_start) DESC,id DESC");return s.list(sql.toString(),args.toArray()).stream().map(r->detail(id(r,"id"))).toList();}
    Map<String,Object> schedule(long mid,LocalDate date){auth.owner(auth.current(),mid);s.one("SELECT id FROM masters WHERE id=?",mid);return Map.of("workIntervals",s.list("SELECT * FROM work_intervals WHERE master_id=? AND starts_at<? AND ends_at>? ORDER BY starts_at",mid,day(date.plusDays(1)),day(date)),"appointments",list(date,null,mid));}
    @Transactional public Map<String,Object> change(long id,String action,Map<String,Object> b){
        var a=auth.require(Set.of("CONFIRM","REJECT","COMPLETE").contains(action)?"MASTER":"ADMIN");long mid=id(s.one("SELECT master_id FROM appointments WHERE id=?",id),"masterId");auth.owner(a,mid);var locked=s.lockMaster(mid);if(a.role().equals("MASTER")&&!Boolean.TRUE.equals(locked.get("isActive")))throw ApiError.denied();var old=s.one("SELECT * FROM appointments WHERE id=? FOR UPDATE",id);if(!Rules.transition((String)old.get("status"),action))throw ApiError.state();
        switch(action){
            case "CONFIRM" -> {var start=time(b,"startsAt");long duration=id(b,"durationMinutes");if(duration>480||!Rules.duration((int)duration))throw ApiError.invalid("Длительность 30–480 минут, шаг 30.");var end=start.plusMinutes(duration);available(mid,start,end,id);s.update("UPDATE appointments SET starts_at=?,ends_at=?,agreed_price=?,status='CONFIRMED' WHERE id=?",start,end,money(b,"agreedPrice",false),id);plan(id,start);}
            case "REJECT" -> {s.update("UPDATE appointments SET status='REJECTED',rejection_reason=? WHERE id=?",text(b,"rejectionReason",4000),id);cancelReminder(id);}
            case "CANCEL" -> {s.update("UPDATE appointments SET status='CANCELLED' WHERE id=?",id);cancelReminder(id);}
            case "COMPLETE" -> {if(time(old.get("endsAt")).isAfter(now()))throw ApiError.state();s.update("UPDATE appointments SET status='COMPLETED' WHERE id=?",id);cancelReminder(id);}
            case "RESCHEDULE" -> {var prev=time(old.get("startsAt"));if(!prev.isAfter(now()))throw ApiError.state();var start=time(b,"startsAt");var end=start.plus(Duration.between(prev,time(old.get("endsAt"))));available(mid,start,end,id);s.update("UPDATE appointments SET starts_at=?,ends_at=? WHERE id=?",start,end,id);plan(id,start);}
            default -> throw ApiError.invalid("Неизвестное действие.");
        }return detail(id);
    }
    void plan(long id,OffsetDateTime start){for(var r:s.list("SELECT lead_hours FROM reminders WHERE appointment_id=? FOR UPDATE",id)){var send=start.minusHours(((Number)r.get("leadHours")).longValue());s.update("UPDATE reminders SET send_at=?,status=?,sent_at=NULL WHERE appointment_id=?",send,Rules.reminderStatus(send,now()),id);}}
    void cancelReminder(long id){s.update("UPDATE reminders SET status='CANCELLED',sent_at=NULL WHERE appointment_id=? AND status<>'SENT'",id);}
}
@RestController @RequestMapping("/api")
class BookingController {
    final Booking b;BookingController(Booking b){this.b=b;}
    @GetMapping("/config")
    Map<String, String> config() {
        return Map.of("zone", b.zoneId());
    }
    @GetMapping("/masters/{id}/availability") List<String> slots(@PathVariable long id,@RequestParam @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate date){return b.slots(id,date);}
    @PostMapping("/appointments") @ResponseStatus(HttpStatus.CREATED) Map<String,Object> create(@RequestBody Map<String,Object> data){return b.create(data);}
    @GetMapping("/appointments") Object list(@RequestParam(required=false) @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate date,@RequestParam(required=false) String status,@RequestParam(required=false) Long masterId){return b.list(date,status,masterId);}
    @GetMapping("/appointments/{id}") Object get(@PathVariable long id){return b.get(id);}
    @GetMapping("/staff/masters/{id}/schedule") Object schedule(@PathVariable long id,@RequestParam @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate date){return b.schedule(id,date);}
    @PatchMapping("/appointments/{id}/decision") Object decision(@PathVariable long id,@RequestBody Map<String,Object> data){String a=text(data,"decision",10);if(!Set.of("CONFIRM","REJECT").contains(a))throw ApiError.invalid("Выберите решение.");return b.change(id,a,data);}
    @PatchMapping("/appointments/{id}/complete") Object complete(@PathVariable long id){return b.change(id,"COMPLETE",Map.of());}
    @PatchMapping("/appointments/{id}/cancel") Object cancel(@PathVariable long id){return b.change(id,"CANCEL",Map.of());}
    @PatchMapping("/appointments/{id}/reschedule") Object reschedule(@PathVariable long id,@RequestBody Map<String,Object> data){return b.change(id,"RESCHEDULE",data);}
}
