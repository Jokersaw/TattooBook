package ru.tattoobook;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.config.annotation.*;
@Service
class Media {
    final Store s;final Auth auth;final Path root;final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(Media.class);
    Media(Store s,Auth a,@Value("${tattoo.media}") String root){this.s=s;auth=a;this.root=Path.of(root).toAbsolutePath().normalize();}
    String save(MultipartFile f){if(f.isEmpty()||f.getSize()>10*1024*1024)throw ApiError.invalid("Выберите изображение до 10 МБ.");try{byte[] bytes=f.getBytes();String ext=null;if(bytes.length>=8&&bytes[0]==(byte)0x89&&bytes[1]=='P'&&bytes[2]=='N'&&bytes[3]=='G'&&bytes[4]==13&&bytes[5]==10&&bytes[6]==26&&bytes[7]==10)ext="png";else if(bytes.length>=3&&bytes[0]==(byte)0xff&&bytes[1]==(byte)0xd8&&bytes[2]==(byte)0xff)ext="jpg";else if(bytes.length>=12&&new String(bytes,0,4,java.nio.charset.StandardCharsets.US_ASCII).equals("RIFF")&&new String(bytes,8,4,java.nio.charset.StandardCharsets.US_ASCII).equals("WEBP"))ext="webp";if(ext==null)throw new ApiError(415,"UNSUPPORTED_MEDIA","Выберите JPEG, PNG или WebP.");Files.createDirectories(root);String filename=UUID.randomUUID()+"."+ext;Files.write(root.resolve(filename),bytes,StandardOpenOption.CREATE_NEW);return "/media/"+filename;}catch(IOException e){throw new ApiError(500,"INTERNAL_ERROR","Не удалось сохранить файл.");}}
    void remove(String url){if(url==null||!url.matches("/media/[a-f0-9-]+\\.(jpg|png|webp)"))return;try{Files.deleteIfExists(root.resolve(url.substring(7)));}catch(IOException e){log.warn("code=MEDIA_CLEANUP_FAILED");}}
    void cleanup(String fresh,String old){TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCompletion(int status){if(status==STATUS_COMMITTED)remove(old);else remove(fresh);}});}
    @Transactional public Map<String,Object> upload(long mid,MultipartFile file,Long style,boolean portrait){auth.require("ADMIN");var master=s.lockMaster(mid);if(style!=null&&!s.exists("SELECT 1 FROM styles WHERE id=?",style))throw ApiError.invalid("Стиль не найден.");String url=save(file);cleanup(url,portrait?(String)master.get("photoUrl"):null);if(portrait){s.update("UPDATE masters SET photo_url=? WHERE id=?",url,mid);return Map.of("photoUrl",url);}long id=s.insert("INSERT INTO portfolio_photos(master_id,style_id,image_url) VALUES (?,?,?) RETURNING id",mid,style,url);return s.one("SELECT id,image_url,style_id FROM portfolio_photos WHERE id=?",id);}
    @Transactional public void delete(long mid,long id){auth.require("ADMIN");s.lockMaster(mid);var p=s.one("SELECT image_url FROM portfolio_photos WHERE master_id=? AND id=?",mid,id);s.update("DELETE FROM portfolio_photos WHERE id=?",id);cleanup(null,(String)p.get("imageUrl"));}
}
@Configuration
class MediaConfig implements WebMvcConfigurer {

    private final Path root;

    MediaConfig(@Value("${tattoo.media}") String root) {
        this.root = Path.of(root)
                .toAbsolutePath()
                .normalize();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String uri = root.toUri().toString();

        registry.addResourceHandler("/media/**")
                .addResourceLocations(
                        uri.endsWith("/") ? uri : uri + "/"
                );
    }
}
@RestController @RequestMapping("/api/admin/masters/{mid}")
class MediaController {
    final Media m;MediaController(Media m){this.m=m;}
    @PutMapping("/photo") Object photo(@PathVariable long mid,@RequestParam MultipartFile file){return m.upload(mid,file,null,true);}
    @PostMapping("/portfolio") @ResponseStatus(HttpStatus.CREATED) Object portfolio(@PathVariable long mid,@RequestParam MultipartFile file,@RequestParam(required=false) Long styleId){return m.upload(mid,file,styleId,false);}
    @DeleteMapping("/portfolio/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) void delete(@PathVariable long mid,@PathVariable long id){m.delete(mid,id);}
}
