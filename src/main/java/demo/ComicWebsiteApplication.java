package demo;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication @RestController @RequestMapping("/api")
public class ComicWebsiteApplication {
 private final JdbcTemplate db;
 private final Map<String,List<String>> fields=Map.of(
 "genres",List.of("name","description"),"regions",List.of("name"),
 "comics",List.of("genre_id","region_id","title","author","description","price","status"),
 "chapters",List.of("comic_id","chapter_no","title","content","image_urls"),
 "update_plans",List.of("comic_id","planned_date","notes","status"),
 "news",List.of("title","content","published_at"));
 public ComicWebsiteApplication(JdbcTemplate db){this.db=db;}
 public static void main(String[] args){SpringApplication.run(ComicWebsiteApplication.class,args);}
 private void check(String m){if(!fields.containsKey(m))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"未知模块");}
 private Map<String,Object> clean(String m,Map<String,Object>b){Map<String,Object>d=new LinkedHashMap<>();for(String f:fields.get(m)){if(!b.containsKey(f))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"缺少字段 "+f);d.put(f,b.get(f));}return d;}
 @GetMapping("/{module}") public List<Map<String,Object>> list(@PathVariable String module){check(module);return db.queryForList("SELECT "+(module.equals("chapters")?"id,comic_id,chapter_no,title":"*")+" FROM "+module+" ORDER BY id DESC");}
 @PostMapping("/{module}") public Map<String,Object> create(@PathVariable String module,@RequestBody Map<String,Object>b){check(module);long id=new SimpleJdbcInsert(db).withTableName(module).usingGeneratedKeyColumns("id").executeAndReturnKey(clean(module,b)).longValue();return Map.of("id",id);}
 @PutMapping("/{module}/{id}") public Map<String,Object> update(@PathVariable String module,@PathVariable long id,@RequestBody Map<String,Object>b){check(module);Map<String,Object>d=clean(module,b);String set=String.join(",",d.keySet().stream().map(k->k+"=?").toList());Object[]a=Arrays.copyOf(d.values().toArray(),d.size()+1);a[d.size()]=id;db.update("UPDATE "+module+" SET "+set+" WHERE id=?",a);return Map.of("ok",true);}
 @DeleteMapping("/{module}/{id}") public Map<String,Object> delete(@PathVariable String module,@PathVariable long id){check(module);db.update("DELETE FROM "+module+" WHERE id=?",id);return Map.of("ok",true);}
 @PostMapping("/reader") public Map<String,Object> reader(@RequestBody Map<String,String>b){String name=Objects.toString(b.get("name"),"").trim();if(name.isEmpty()||name.length()>80)throw bad("请输入读者名称");db.update("INSERT INTO readers(name,balance) VALUES(?,0) ON DUPLICATE KEY UPDATE name=name",name);return db.queryForMap("SELECT id,name,balance FROM readers WHERE name=?",name);}
 @GetMapping("/reader/{id}") public Map<String,Object> profile(@PathVariable long id){return db.queryForMap("SELECT id,name,balance FROM readers WHERE id=?",id);}
 private ResponseStatusException bad(String s){return new ResponseStatusException(HttpStatus.BAD_REQUEST,s);}
 private long readerId(Map<String,Object>b){return Long.parseLong(String.valueOf(b.get("reader_id")));}
 @PostMapping("/recharge") @Transactional public Map<String,Object> recharge(@RequestBody Map<String,Object>b){long id=readerId(b);BigDecimal amount=new BigDecimal(String.valueOf(b.get("amount")));if(amount.signum()<=0||amount.compareTo(new BigDecimal("10000"))>0||amount.scale()>2)throw bad("充值金额须大于零且不超过10000元，最多两位小数");if(db.update("UPDATE readers SET balance=balance+? WHERE id=?",amount,id)!=1)throw bad("读者不存在");db.update("INSERT INTO recharges(reader_id,amount) VALUES(?,?)",id,amount);return profile(id);}
 @PostMapping("/purchase/{comicId}") @Transactional public Map<String,Object> purchase(@PathVariable long comicId,@RequestBody Map<String,Object>b){long id=readerId(b);Integer n=db.queryForObject("SELECT COUNT(*) FROM purchases WHERE reader_id=? AND comic_id=?",Integer.class,id,comicId);if(n!=null&&n>0)return Map.of("ok",true);BigDecimal price=db.queryForObject("SELECT price FROM comics WHERE id=?",BigDecimal.class,comicId);if(price==null||price.signum()<0)throw bad("漫画价格无效");if(db.update("UPDATE readers SET balance=balance-? WHERE id=? AND balance>=?",price,id,price)!=1)throw bad("余额不足");db.update("INSERT INTO purchases(reader_id,comic_id,amount) VALUES(?,?,?)",id,comicId,price);return Map.of("ok",true);}
 @PostMapping("/read/{chapterId}") @Transactional public Map<String,Object> read(@PathVariable long chapterId,@RequestBody Map<String,Object>b){long id=readerId(b);Map<String,Object>c=db.queryForMap("SELECT ch.*,c.price,c.title comic_title FROM chapters ch JOIN comics c ON c.id=ch.comic_id WHERE ch.id=?",chapterId);if(((BigDecimal)c.get("price")).signum()>0){Integer n=db.queryForObject("SELECT COUNT(*) FROM purchases WHERE reader_id=? AND comic_id=?",Integer.class,id,c.get("comic_id"));if(n==null||n==0)throw bad("请先订购漫画");}db.update("INSERT INTO reading_history(reader_id,chapter_id) VALUES(?,?) ON DUPLICATE KEY UPDATE read_at=CURRENT_TIMESTAMP",id,chapterId);return c;}
 @GetMapping("/history/{id}") public List<Map<String,Object>> history(@PathVariable long id){return db.queryForList("SELECT h.read_at,ch.id chapter_id,ch.title chapter_title,c.title comic_title FROM reading_history h JOIN chapters ch ON ch.id=h.chapter_id JOIN comics c ON c.id=ch.comic_id WHERE h.reader_id=? ORDER BY h.read_at DESC",id);}
 @GetMapping("/purchases/{id}") public List<Map<String,Object>> purchases(@PathVariable long id){return db.queryForList("SELECT p.*,c.title FROM purchases p JOIN comics c ON c.id=p.comic_id WHERE p.reader_id=? ORDER BY p.id DESC",id);}
 @GetMapping("/recharges/{id}") public List<Map<String,Object>> recharges(@PathVariable long id){return db.queryForList("SELECT * FROM recharges WHERE reader_id=? ORDER BY id DESC",id);}
 @GetMapping("/forum") public List<Map<String,Object>> forum(){return db.queryForList("SELECT p.*,r.name author FROM forum_posts p JOIN readers r ON r.id=p.reader_id ORDER BY p.id DESC");}
 @PostMapping("/forum") public Map<String,Object> post(@RequestBody Map<String,Object>b){long id=new SimpleJdbcInsert(db).withTableName("forum_posts").usingGeneratedKeyColumns("id").executeAndReturnKey(Map.of("reader_id",readerId(b),"title",b.get("title"),"content",b.get("content"))).longValue();return Map.of("id",id);}
 @GetMapping("/forum/{id}/replies") public List<Map<String,Object>> replies(@PathVariable long id){return db.queryForList("SELECT f.*,r.name author FROM forum_replies f JOIN readers r ON r.id=f.reader_id WHERE post_id=? ORDER BY f.id",id);}
 @PostMapping("/forum/{id}/replies") public Map<String,Object> reply(@PathVariable long id,@RequestBody Map<String,Object>b){db.update("INSERT INTO forum_replies(post_id,reader_id,content) VALUES(?,?,?)",id,readerId(b),b.get("content"));return Map.of("ok",true);}
}
