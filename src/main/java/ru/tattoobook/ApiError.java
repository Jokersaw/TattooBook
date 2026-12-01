package ru.tattoobook;
import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
class ApiError extends RuntimeException {
    final int status; final String code;
    ApiError(int status,String code,String message) { super(message);this.status=status;this.code=code; }
    static ApiError invalid(String msg){return new ApiError(400,"VALIDATION_ERROR",msg);}
    static ApiError absent(){return new ApiError(404,"NOT_FOUND","Объект не найден.");}
    static ApiError denied(){return new ApiError(403,"ACCESS_DENIED","Нет доступа.");}
    static ApiError time(){return new ApiError(409,"TIME_CONFLICT","Это время недоступно. Выберите другое.");}
    static ApiError state(){return new ApiError(409,"STATUS_CONFLICT","Действие недоступно в текущем статусе.");}
    static ApiError schedule(){return new ApiError(409,"SCHEDULE_CONFLICT","Изменение нарушает расписание или подтверждённую запись.");}
}
@RestControllerAdvice
class Errors {
    private static final Logger log=LoggerFactory.getLogger(Errors.class);
    @ExceptionHandler(ApiError.class) ResponseEntity<?> api(ApiError e,HttpServletRequest req){ return response(e.status,e.code,e.getMessage(),req); }
    @ExceptionHandler({HttpMessageNotReadableException.class,MissingServletRequestParameterException.class,IllegalArgumentException.class}) ResponseEntity<?> invalid(Exception e,HttpServletRequest req){return response(400,"VALIDATION_ERROR","Проверьте параметры запроса.",req);}
    @ExceptionHandler(MaxUploadSizeExceededException.class) ResponseEntity<?> large(Exception e,HttpServletRequest req){return response(413,"FILE_TOO_LARGE","Выберите файл до 10 МБ.",req);}
    @ExceptionHandler(DataIntegrityViolationException.class) ResponseEntity<?> integrity(DataIntegrityViolationException e,HttpServletRequest req){
        Throwable x=e; while(x!=null && !(x instanceof java.sql.SQLException))x=x.getCause();
        String state=x instanceof java.sql.SQLException s?s.getSQLState():"";
        if("23P01".equals(state)) return response(409,req.getRequestURI().contains("work-intervals")?"SCHEDULE_CONFLICT":"TIME_CONFLICT","Интервал недоступен.",req);
        if("23505".equals(state)) return response(409,"DUPLICATE_VALUE","Такое значение уже существует.",req);
        if("23503".equals(state)||"23514".equals(state)||"22001".equals(state)) return response(400,"VALIDATION_ERROR","Проверьте значения полей.",req);
        return response(500,"INTERNAL_ERROR","Не удалось выполнить действие.",req);
    }
    @ExceptionHandler(
            org.springframework.web.servlet.resource.NoResourceFoundException.class
    )
    ResponseEntity<?> notFound(
            Exception e, HttpServletRequest req) {
        return response(
                404,
                "NOT_FOUND",
                "Ресурс не найден.",
                req
        );
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<?> unexpected(
            Exception e, HttpServletRequest req) {
        log.error("Unexpected error: {} {}",
                req.getMethod(), req.getRequestURI(), e);

        return response(
                500,
                "INTERNAL_ERROR",
                "Не удалось выполнить действие. Повторите позже.",
                req
        );
    }
    private ResponseEntity<?> response(int status,String code,String msg,HttpServletRequest req){
        String id=UUID.randomUUID().toString(); log.warn("code={} correlationId={} status={}",code,id,status); return ResponseEntity.status(status).body(Map.of("code",code,"message",msg,"correlationId",id));
    }
}
