package ru.tattoobook;
import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.*;
import static ru.tattoobook.Store.*;
@Service
class Reminder {
    final Store s;final Booking booking;final JavaMailSender mail;final TransactionTemplate tx;final String from;final Logger log=LoggerFactory.getLogger(Reminder.class);
    Reminder(Store s,Booking b,JavaMailSender mail,TransactionTemplate tx,@Value("${tattoo.mail.from}") String from){this.s=s;booking=b;this.mail=mail;this.tx=tx;this.from=from;}
    @Scheduled(fixedDelay=60000) void run(){for(var row:s.list("SELECT a.id FROM reminders r JOIN appointments a ON a.id=r.appointment_id WHERE r.status='SCHEDULED' AND r.send_at<=now() AND a.status='CONFIRMED' ORDER BY r.send_at")){long id=id(row,"id");try{tx.executeWithoutResult(status->send(id));}catch(RuntimeException e){log.warn("code=REMINDER_PROCESS_FAILED appointmentId={}",id);}}}
    private void send(long id){long mid=id(s.one("SELECT master_id FROM appointments WHERE id=?",id),"masterId");var master=s.lockMaster(mid);var a=s.one("SELECT * FROM appointments WHERE id=? FOR UPDATE",id);var r=s.one("SELECT * FROM reminders WHERE appointment_id=? FOR UPDATE",id);if(!"CONFIRMED".equals(a.get("status"))||!"SCHEDULED".equals(r.get("status"))||time(r.get("sendAt")).isAfter(booking.now()))return;if(!time(a.get("startsAt")).isAfter(booking.now())){s.update("UPDATE reminders SET status='SKIPPED' WHERE appointment_id=?",id);return;}
        try{var message=new SimpleMailMessage();message.setFrom(from);message.setTo((String)r.get("email"));message.setSubject("TattooBook — напоминание о сеансе");message.setText("Ваш сеанс: "+time(a.get("startsAt")).atZoneSameInstant(booking.zone).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))+". Мастер: "+master.get("fullName")+". Возьмите документ для подтверждения возраста.");mail.send(message);}catch(RuntimeException e){s.update("UPDATE reminders SET status='FAILED' WHERE appointment_id=?",id);log.warn("code=MAIL_SEND_FAILED appointmentId={}",id);return;}s.update("UPDATE reminders SET status='SENT',sent_at=now() WHERE appointment_id=?",id);
    }
}
