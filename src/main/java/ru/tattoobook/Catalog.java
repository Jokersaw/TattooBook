package ru.tattoobook;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import static ru.tattoobook.Store.*;
@Service
class Catalog {
    final Store s;final Auth auth;final org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder encoder;
    Catalog(Store s,Auth a,org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder e){this.s=s;auth=a;encoder=e;}
    public void requireAdmin() {
        auth.require("ADMIN");
    }
    List<Map<String,Object>> styles(){return s.list("SELECT id,name FROM styles ORDER BY name");}
    Map<String,Object> master(long id,boolean admin,boolean portfolio){
        var r=s.one("SELECT m.id,m.full_name,m.description,m.photo_url,m.hourly_rate"+(admin?",m.is_active,st.email":"")+" FROM masters m JOIN staff st ON st.id=m.staff_id WHERE m.id=?"+(admin?"":" AND m.is_active"),id);
        r.put("styles",s.list("SELECT s.id,s.name FROM styles s JOIN master_styles ms ON ms.style_id=s.id WHERE ms.master_id=? ORDER BY s.name",id));if(portfolio)r.put("portfolio",s.list("SELECT id,image_url,style_id FROM portfolio_photos WHERE master_id=? ORDER BY id",id));return r;
    }
    List<Map<String,Object>> masters(Long style,boolean admin){return (style==null?s.list("SELECT id FROM masters WHERE "+(admin?"true":"is_active")+" ORDER BY full_name"):s.list("SELECT m.id FROM masters m JOIN master_styles ms ON ms.master_id=m.id WHERE m.is_active AND ms.style_id=? ORDER BY m.full_name",style)).stream().map(r->master(id(r,"id"),admin,false)).toList();}
    @Transactional public Map<String,Object> save(Long mid,Map<String,Object> b){auth.require("ADMIN");String name=text(b,"fullName",150),email=email(b,"email"),desc=Objects.toString(b.get("description"),"");var rate=money(b,"hourlyRate",true);if(!(b.get("styleIds") instanceof List<?> ids))throw ApiError.invalid("Выберите стили.");var styles=new LinkedHashSet<Long>();for(var v:ids){long id=id(Map.of("id",v),"id");if(!s.exists("SELECT 1 FROM styles WHERE id=?",id))throw ApiError.invalid("Стиль не найден.");styles.add(id);}
        if(mid==null){String pass=Objects.toString(b.get("password"),"");if(pass.length()<8||pass.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw ApiError.invalid("Пароль: минимум 8 символов, максимум 72 байта.");long sid=s.insert("INSERT INTO staff(email,password_hash,role_code) VALUES (?,?,'MASTER') RETURNING id",email,encoder.encode(pass));mid=s.insert("INSERT INTO masters(staff_id,full_name,description,hourly_rate) VALUES (?,?,?,?) RETURNING id",sid,name,desc,rate);}
        else{var m=s.lockMaster(mid);s.update("UPDATE staff SET email=? WHERE id=?",email,id(m,"staffId"));s.update("UPDATE masters SET full_name=?,description=?,hourly_rate=? WHERE id=?",name,desc,rate,mid);s.update("DELETE FROM master_styles WHERE master_id=?",mid);}
        for(long style:styles)s.update("INSERT INTO master_styles(master_id,style_id) VALUES (?,?)",mid,style);return master(mid,true,true);
    }
    @Transactional public Map<String,Object> deactivate(long id){auth.require("ADMIN");s.lockMaster(id);if(s.exists("SELECT 1 FROM appointments WHERE master_id=? AND status='CONFIRMED'",id))throw ApiError.schedule();s.update("UPDATE masters SET is_active=false WHERE id=?",id);return master(id,true,true);}
    @Transactional public Map<String,Object> style(Long id,Map<String,Object> b){auth.require("ADMIN");String name=text(b,"name",100);if(id==null)id=s.insert("INSERT INTO styles(name) VALUES (?) RETURNING id",name);else if(s.update("UPDATE styles SET name=? WHERE id=?",name,id)==0)throw ApiError.absent();return s.one("SELECT * FROM styles WHERE id=?",id);}
    @Transactional public Map<String,Object> interval(long mid,Long iid,Map<String,Object> b,boolean delete){auth.require("ADMIN");s.lockMaster(mid);if(iid!=null&&!s.exists("SELECT 1 FROM work_intervals WHERE id=? AND master_id=?",iid,mid))throw ApiError.absent();
        if(delete)s.update("DELETE FROM work_intervals WHERE id=?",iid);else{var start=time(b,"startsAt");var end=time(b,"endsAt");if(!end.isAfter(start))throw ApiError.invalid("Конец должен быть позже начала.");if(iid==null)iid=s.insert("INSERT INTO work_intervals(master_id,starts_at,ends_at) VALUES (?,?,?) RETURNING id",mid,start,end);else s.update("UPDATE work_intervals SET starts_at=?,ends_at=? WHERE id=?",start,end,iid);}
        if(s.exists("SELECT 1 FROM appointments a WHERE a.master_id=? AND a.status='CONFIRMED' AND NOT EXISTS (SELECT 1 FROM work_intervals w WHERE w.master_id=a.master_id AND w.starts_at<=a.starts_at AND w.ends_at>=a.ends_at)",mid))throw ApiError.schedule();return delete?Map.of():s.one("SELECT * FROM work_intervals WHERE id=?",iid);
    }
}
@RestController @RequestMapping("/api")
class CatalogController {
    final Catalog c;CatalogController(Catalog c){this.c=c;}
    @GetMapping("/styles") Object styles(){return c.styles();}
    @GetMapping("/masters") Object masters(@RequestParam(required=false) Long styleId){return c.masters(styleId,false);}
    @GetMapping("/masters/{id}") Object master(@PathVariable long id){return c.master(id,false,true);}
    @GetMapping("/admin/masters") Object admin(){c.requireAdmin();return c.masters(null,true);}
    @GetMapping("/admin/masters/{id}") Object adminMaster(@PathVariable long id){c.requireAdmin();return c.master(id,true,true);}
    @PostMapping("/admin/masters") @ResponseStatus(HttpStatus.CREATED) Object create(@RequestBody Map<String,Object> data){return c.save(null,data);}
    @PatchMapping("/admin/masters/{id}") Object update(@PathVariable long id,@RequestBody Map<String,Object> data){return c.save(id,data);}
    @PatchMapping("/admin/masters/{id}/deactivate") Object deactivate(@PathVariable long id){return c.deactivate(id);}
    @PostMapping("/admin/styles") @ResponseStatus(HttpStatus.CREATED) Object createStyle(@RequestBody Map<String,Object> data){return c.style(null,data);}
    @PatchMapping("/admin/styles/{id}") Object updateStyle(@PathVariable long id,@RequestBody Map<String,Object> data){return c.style(id,data);}
    @PostMapping("/admin/masters/{id}/work-intervals") @ResponseStatus(HttpStatus.CREATED) Object interval(@PathVariable long id,@RequestBody Map<String,Object> data){return c.interval(id,null,data,false);}
    @PatchMapping("/admin/masters/{id}/work-intervals/{iid}") Object updateInterval(@PathVariable long id,@PathVariable long iid,@RequestBody Map<String,Object> data){return c.interval(id,iid,data,false);}
    @DeleteMapping("/admin/masters/{id}/work-intervals/{iid}") @ResponseStatus(HttpStatus.NO_CONTENT) void deleteInterval(@PathVariable long id,@PathVariable long iid){c.interval(id,iid,Map.of(),true);}
}
