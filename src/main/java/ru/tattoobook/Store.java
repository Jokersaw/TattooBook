package ru.tattoobook;
import java.time.*;
import java.math.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
@Repository
class Store {
    final JdbcTemplate db;
    Store(JdbcTemplate db){this.db=db;}
    List<Map<String,Object>> list(String sql,Object... args){return db.queryForList(sql,args).stream().map(Store::camel).toList();}
    Map<String,Object> one(String sql,Object... args){var rows=list(sql,args);if(rows.isEmpty())throw ApiError.absent();return rows.getFirst();}
    long insert(String sql,Object... args){return Objects.requireNonNull(db.queryForObject(sql,Long.class,args));}
    int update(String sql,Object... args){return db.update(sql,args);}
    boolean exists(String sql,Object... args){return Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS ("+sql+")",Boolean.class,args));}
    static Map<String,Object> camel(Map<String,Object> raw){var out=new LinkedHashMap<String,Object>();raw.forEach((k,v)->{var p=k.split("_");var name=new StringBuilder(p[0]);for(int i=1;i<p.length;i++)name.append(Character.toUpperCase(p[i].charAt(0))).append(p[i].substring(1));out.put(name.toString(),v instanceof java.sql.Timestamp t?t.toInstant().toString():v);});return out;}
    static long id(Map<String,Object> m,String key){try {long n=Long.parseLong(Objects.toString(m.get(key),""));if(n<=0)throw new IllegalArgumentException();return n;}catch(Exception e){throw ApiError.invalid("Некорректное поле: "+key);}}
    static String text(Map<String,Object> m,String k,int max){String s=Objects.toString(m.get(k),"").trim();if(s.isEmpty()||s.length()>max)throw ApiError.invalid("Проверьте поле: "+k);return s;}
    static OffsetDateTime time(Map<String,Object> m,String k){try{return OffsetDateTime.parse(text(m,k,64));}catch(Exception e){throw ApiError.invalid("Некорректная дата: "+k);}}
    static OffsetDateTime time(Object o){return OffsetDateTime.parse(o.toString());}
    static BigDecimal money(Map<String,Object> m,String k,boolean positive){try{var v=new BigDecimal(text(m,k,32));if(v.signum()<0||(positive&&v.signum()==0)||v.compareTo(new BigDecimal("9999999999.99"))>0||v.stripTrailingZeros().scale()>2)throw new IllegalArgumentException();return v;}catch(Exception e){throw ApiError.invalid("Некорректная сумма: "+k);}}
    static String email(Map<String,Object> m,String key){String v=text(m,key,254);if(!v.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))throw ApiError.invalid("Проверьте email.");return v;}
    Map<String,Object> lockMaster(long id){return one("SELECT * FROM masters WHERE id=? FOR UPDATE",id);}
}
