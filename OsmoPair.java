package com.example.osmopair;

import android.app.Activity;
import android.app.Fragment;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

@SuppressWarnings("deprecation")
public class OsmoPair extends Fragment {
  static final int PICK=7401,TREE=7402,ICON=7403;
  static final int BG=0xff0a101b,CARD=0xff1b2940,MINT=0xff66efd1,WHITE=0xfff2f6ff;
  static final Pattern CAMERA=Pattern.compile("^DJI_[0-9]{14}_([0-9]{4})(?:_[^.]+)?[.](MP4|LRF|JPG|JPEG|DNG)$",Pattern.CASE_INSENSITIVE);
  Activity a; ContentResolver cr; SharedPreferences prefs; Uri tree;
  LinearLayout root,rows; TextView path,summary,status,history,pg; EditText number,manual; RadioGroup modes; ProgressBar progress;
  Button cancel,prev,next; ArrayList<View> controls=new ArrayList<View>();
  ArrayList<Item> queue=new ArrayList<Item>(); int page,highest,last; volatile boolean busy,stop; long total,done,since,reportAt; byte[] buffer;
  static class Item {Uri uri;String name;long size=-1,modified,added;}
  static class Scan {int highest;Set<String> names=new HashSet<String>();}
  public static void open(Activity a){
    if(a.getFragmentManager().findFragmentByTag("osmo3")==null)
      a.getFragmentManager().beginTransaction().add(new OsmoPair(),"osmo3").commit();
  }
  public OsmoPair(){}
  @Override public void onCreate(Bundle b){super.onCreate(b);a=getActivity();cr=a.getContentResolver();prefs=a.getSharedPreferences("osmo_pair_4",0);last=prefs.getInt("last",0);String t=prefs.getString("tree",null);if(t!=null)tree=Uri.parse(t);}
  @Override public void onActivityCreated(Bundle b){super.onActivityCreated(b);a=getActivity();build();if(tree!=null)scanAsync();}
  @Override public void onDestroy(){stop=true;super.onDestroy();}
  int dp(int v){return Math.round(v*a.getResources().getDisplayMetrics().density);}
  void pad(View v,int n){int k=dp(n);v.setPadding(k,k,k,k);}
  void shape(View v,int color){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(14));v.setBackground(g);}
  void add(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(8);l.addView(v,p);}
  TextView text(LinearLayout l,String s,int size){TextView v=new TextView(a);v.setTextColor(WHITE);v.setTextSize(size);v.setText(s);pad(v,4);add(l,v);return v;}
  EditText edit(String s){EditText e=new EditText(a);shape(e,CARD);e.setTextColor(WHITE);e.setTextSize(18);e.setSingleLine(true);e.setInputType(2);e.setText(s);pad(e,12);add(root,e);controls.add(e);return e;}
  Button button(LinearLayout l,String s,boolean accent,final Runnable action){Button v=new Button(a);v.setText(s);v.setAllCaps(false);v.setTextColor(accent?BG:WHITE);shape(v,accent?MINT:CARD);pad(v,10);v.setOnClickListener(new View.OnClickListener(){public void onClick(View w){action.run();}});add(l,v);if(l==root)controls.add(v);return v;}
  String four(int n){return String.format(Locale.US,"%04d",n);}
  String stamp(long ms){return new SimpleDateFormat("yyyyMMddHHmmss",Locale.US).format(new Date(ms));}
  String size(long n){return n<0?"Размер неизвестен":String.format(Locale.US,n>=1000000000L?"%.2f ГБ":"%.2f МБ",n/(n>=1000000000L?1e9:1e6));}
  void build(){
    controls.clear();ScrollView scroll=new ScrollView(a);scroll.setBackgroundColor(BG);root=new LinearLayout(a);root.setOrientation(LinearLayout.VERTICAL);pad(root,16);scroll.addView(root);a.setContentView(scroll);
    if(Build.VERSION.SDK_INT>=21){a.getWindow().setStatusBarColor(BG);a.getWindow().setNavigationBarColor(BG);}
    scroll.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener(){public WindowInsets onApplyWindowInsets(View v,WindowInsets i){v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;}});scroll.requestApplyInsets();
    ImageView logo=new ImageView(a);logo.setImageBitmap(icon(256));logo.setAdjustViewBounds(true);logo.setMaxHeight(dp(84));add(root,logo);
    text(root,"Osmo Pair   /   04",27).setTextColor(MINT);text(root,"Один MP4 → два одинаковых файла. Без изменения кодека.",14);
    button(root,"1   Выбрать папку на SD / телефоне",true,new Runnable(){public void run(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(1|2|64|128);launch(i,TREE);}});
    path=text(root,"Папка ещё не выбрана",14);
    button(root,"Пересчитать номера в папке",false,new Runnable(){public void run(){if(tree!=null)scanAsync();}});
    history=text(root,"",15);number=edit("");setNext();
    text(root,"Дата и время в имени",17);modes=new RadioGroup(a);String[] labels={"Время добавления","Дата изменения (если доступна)","Ввести вручную: ГГГГММДДччммсс"};for(int i=0;i<3;i++){RadioButton r=new RadioButton(a);r.setId(700+i);r.setText(labels[i]);r.setTextColor(WHITE);modes.addView(r);controls.add(r);}add(root,modes);manual=edit(stamp(System.currentTimeMillis()));modes.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener(){public void onCheckedChanged(RadioGroup g,int id){manual.setVisibility(id==702?View.VISIBLE:View.GONE);}});modes.check(700);
    button(root,"＋ Добавить MP4 из галереи / файлов",true,new Runnable(){public void run(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("video/mp4");i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);i.addFlags(1);launch(i,PICK);}});
    summary=text(root,"",16);rows=new LinearLayout(a);rows.setOrientation(LinearLayout.VERTICAL);add(root,rows);pg=text(root,"",13);
    prev=button(root,"‹ Предыдущие 10",false,new Runnable(){public void run(){page--;render();}});next=button(root,"Следующие 10 ›",false,new Runnable(){public void run(){page++;render();}});
    button(root,"Очистить очередь",false,new Runnable(){public void run(){queue.clear();page=0;render();}});
    button(root,"2   Записать все пары в папку",true,new Runnable(){public void run(){start(0);}});
    button(root,"Записать только первую пару",false,new Runnable(){public void run(){start(1);}});
    button(root,"Собрать ZIP в выбранной папке",false,new Runnable(){public void run(){start(2);}});
    progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);add(root,progress);status=text(root,"Готов к работе",16);status.setTextIsSelectable(true);
    cancel=button(root,"Остановить",false,new Runnable(){public void run(){stop=true;status.setText("Завершаю текущую операцию…");}});controls.remove(cancel);cancel.setVisibility(View.GONE);
    text(root,"Не закрывай приложение и не отключай карту до завершения. Пары не перезаписываются. ZIP нужно распаковать. Счётчик общий для всех папок; очередь временная.",14);
    button(root,"Сохранить аватарку PNG 1024 × 1024",false,new Runnable(){public void run(){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/png");i.putExtra(Intent.EXTRA_TITLE,"OsmoPair.png");launch(i,ICON);}});render();
  }
  void launch(Intent i,int code){try{startActivityForResult(i,code);}catch(Exception e){status.setText(error(e));}}
  void setNext(){int n=Math.max(last,highest)+1;number.setText(n>9999?"":four(n));history.setText("Сохранено до: "+four(last)+"   •   В папке: "+four(highest)+"\nСледующий номер"+(n>9999?" — достигнут 9999":""));}
  long weight(List<Item> l){long n=0;for(Item x:l){if(x.size<0)return -1;n+=x.size*2;}return n;}
  void render(){if(root==null)return;int count=queue.size();summary.setText("Видео: "+count+"   •   файлов: "+(count*2)+"\nДля двух копий: "+size(weight(queue)));page=Math.max(0,Math.min(page,Math.max(0,(count-1)/10)));rows.removeAllViews();if(!busy)for(int j=page*10;j<Math.min(count,page*10+10);j++){final Item x=queue.get(j);button(rows,(j+1)+". "+x.name+"   •   "+size(x.size)+"   ×",false,new Runnable(){public void run(){queue.remove(x);render();}});}pg.setText(busy?"Идёт обработка…":count==0?"Очередь пуста":"Нажми на ролик, чтобы убрать его из очереди. Страница "+(page+1));prev.setVisibility(!busy&&page>0?0:8);next.setVisibility(!busy&&(page+1)*10<count?0:8);}
  String error(Throwable e){return e.getClass().getSimpleName()+": "+String.valueOf(e.getMessage());}
  void ui(final Runnable r){a.runOnUiThread(new Runnable(){public void run(){if(isAdded()&&!a.isFinishing()&&!a.isDestroyed())r.run();}});}
  interface Work {String run() throws Exception;}
  void work(final Work task){if(busy)return;busy=true;stop=false;progress.setProgress(0);progress.setIndeterminate(true);status.setText("Подготовка…");for(View v:controls)v.setEnabled(false);cancel.setVisibility(0);a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);render();new Thread(new Runnable(){public void run(){String result;try{result=task.run();}catch(Exception e){result=error(e);}final String out=result;ui(new Runnable(){public void run(){busy=false;buffer=null;progress.setIndeterminate(false);a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);for(View v:controls)v.setEnabled(true);cancel.setVisibility(8);status.setText(out);render();Toast.makeText(a,out,Toast.LENGTH_LONG).show();}});}}).start();}
  void check() throws IOException{if(stop)throw new IOException("Остановлено пользователем");}
  @Override public void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(result!=Activity.RESULT_OK||data==null||busy)return;final Uri u=data.getData();
    if(req==TREE&&u!=null){try{cr.takePersistableUriPermission(u,data.getFlags()&3);prefs.edit().putString("tree",u.toString()).apply();}catch(Exception e){prefs.edit().remove("tree").apply();}tree=u;highest=0;setNext();scanAsync();}
    else if(req==ICON&&u!=null){work(new Work(){public String run()throws Exception{OutputStream out=output(u);try{if(!icon(1024).compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("PNG");}finally{out.close();}return "Аватарка сохранена";}});}
    else if(req==PICK){final LinkedHashSet<Uri> picks=new LinkedHashSet<Uri>();if(u!=null)picks.add(u);ClipData clip=data.getClipData();if(clip!=null)for(int i=0;i<clip.getItemCount();i++){Uri v=clip.getItemAt(i).getUri();if(v!=null)picks.add(v);}final long t=System.currentTimeMillis();final Set<Uri> old=new HashSet<Uri>();for(Item x:queue)old.add(x.uri);
      work(new Work(){public String run()throws Exception{final ArrayList<Item> added=new ArrayList<Item>();int skipped=0,processed=0;for(Uri v:picks){check();processed++;if(processed==1||processed%10==0){final String note="Читаю список: "+processed+" / "+picks.size();ui(new Runnable(){public void run(){status.setText(note);}});}if(old.contains(v)){skipped++;continue;}try{Item x=meta(v);x.added=t;if(x.size==0||(!x.name.toLowerCase(Locale.US).endsWith(".mp4")&&!"video/mp4".equals(cr.getType(v)))){skipped++;continue;}added.add(x);}catch(Exception e){skipped++;}}ui(new Runnable(){public void run(){queue.addAll(added);}});return "Добавлено: "+added.size()+" • пропущено: "+skipped;}});}
  }
  Item meta(Uri u)throws IOException{Item x=new Item();x.uri=u;x.name="video";Cursor c;try{c=cr.query(u,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE,"last_modified"},null,null,null);}catch(IllegalArgumentException bad){c=cr.query(u,null,null,null,null);}if(c==null)throw new IOException("Нет доступа к файлу");try{if(!c.moveToFirst())throw new IOException("Нет файла");int j=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(j>=0&&!c.isNull(j))x.name=c.getString(j);j=c.getColumnIndex(OpenableColumns.SIZE);if(j>=0&&!c.isNull(j))x.size=c.getLong(j);j=c.getColumnIndex("last_modified");if(j>=0&&!c.isNull(j))x.modified=c.getLong(j);}finally{c.close();}return x;}
  Uri parent(){return DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));}
  Scan scan()throws IOException{Scan s=new Scan();Uri list=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));Cursor c=cr.query(list,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null);if(c==null)throw new IOException("Выбери доступную папку заново");try{while(c.moveToNext()){check();String name=c.getString(0);if(name==null)continue;s.names.add(name.toUpperCase(Locale.US));Matcher m=CAMERA.matcher(name);if(m.matches())s.highest=Math.max(s.highest,Integer.parseInt(m.group(1)));}}finally{c.close();}return s;}
  void scanAsync(){path.setText("Папка: "+DocumentsContract.getTreeDocumentId(tree));work(new Work(){public String run()throws Exception{final Scan s=scan();ui(new Runnable(){public void run(){highest=s.highest;setNext();}});return "Папка проверена. Наибольший номер: "+four(s.highest);}});}
  String base(Item x,int mode,String fixed,int n){return "DJI_"+(mode==702?fixed:stamp(mode==701&&x.modified>0?x.modified:x.added))+"_"+four(n)+"_D";}
  void start(final int kind){if(busy)return;if(tree==null||queue.isEmpty()){status.setText("Выбери папку и добавь видео");return;}final String v=number.getText().toString().trim(),fixed=manual.getText().toString().trim();final int mode=modes.getCheckedRadioButtonId();if(!v.matches("[0-9]{1,4}")){status.setText("Нужен номер 0001–9999");return;}final int first=Integer.parseInt(v);final ArrayList<Item> jobs=new ArrayList<Item>(queue.subList(0,kind==1?1:queue.size()));if(first<1||first+jobs.size()-1>9999){status.setText("Номера только 0001–9999. Уменьши очередь или запиши одну пару.");return;}if(mode==702){try{SimpleDateFormat f=new SimpleDateFormat("yyyyMMddHHmmss",Locale.US);f.setLenient(false);if(!fixed.matches("[0-9]{14}")||!f.format(f.parse(fixed)).equals(fixed))throw new Exception();}catch(Exception e){status.setText("Укажи дату без пробелов, например 20261222003853");return;}}
    String preview=base(jobs.get(0),mode,fixed,first);new android.app.AlertDialog.Builder(a).setTitle(kind==2?"Создать ZIP?":"Записать пары?").setMessage("Папка: "+DocumentsContract.getTreeDocumentId(tree)+"\nВидео: "+jobs.size()+" • "+size(weight(jobs))+"\n"+preview+".MP4\n"+preview+".LRF\nПоследний номер: "+four(first+jobs.size()-1)+(first<=Math.max(last,highest)?"\nВнимание: номер уже использовался!":"")).setNegativeButton("Отмена",null).setPositiveButton("Записать",new DialogInterface.OnClickListener(){public void onClick(DialogInterface d,int w){work(new Work(){public String run()throws Exception{return export(jobs,first,mode,fixed,kind==2);}});}}).show();
  }
  OutputStream output(Uri u)throws IOException{OutputStream out=cr.openOutputStream(u,"w");if(out==null)throw new IOException("Нет доступа на запись");return out;}
  Uri make(Scan s,String name,String type,List<Uri> made)throws Exception{check();if(!s.names.add(name.toUpperCase(Locale.US)))throw new IOException("Уже существует: "+name);Uri u=DocumentsContract.createDocument(cr,parent(),type,name);if(u==null)throw new IOException("Не удалось создать "+name);made.add(u);String actual=meta(u).name;if(!name.equals(actual))throw new IOException("Хранилище изменило имя на "+actual+". Выбери другую папку или ZIP.");return u;}
  void report(final String label,boolean force){long now=SystemClock.elapsedRealtime();if(!force&&now-reportAt<250)return;reportAt=now;final int value=total>0?(int)Math.min(999,1000.0*done/total):0;final String m=label+"\n"+(total>0?String.format(Locale.US,"%.1f%%   ",value/10.0):"")+size(done)+(total>0?" / "+size(total):"")+"   •   "+size((long)(1000.0*done/Math.max(1,now-since)))+"/с";ui(new Runnable(){public void run(){progress.setIndeterminate(total<=0);progress.setProgress(value);status.setText(m);}});}
  long copy(Item x,OutputStream out,String label)throws Exception{check();InputStream in=cr.openInputStream(x.uri);if(in==null)throw new IOException("Не открыть "+x.name);long n=0;try{int len;while((len=in.read(buffer))!=-1){check();if(len==0)continue;out.write(buffer,0,len);n+=len;done+=len;report(label,false);}}finally{in.close();}if(n==0||(x.size>=0&&n!=x.size))throw new IOException("Размер исходника изменился: "+x.name);check();return n;}
  void commit(final int num,final int count,final boolean direct)throws IOException{final int max=Math.max(prefs.getInt("last",0),num);boolean ok=prefs.edit().putInt("last",max).commit();ui(new Runnable(){public void run(){last=max;if(direct)highest=Math.max(highest,num);queue.subList(0,Math.min(count,queue.size())).clear();setNext();}});if(!ok)throw new IOException("Файлы готовы, но счётчик не сохранился. Последний номер "+four(num));}
  String export(ArrayList<Item> jobs,int first,int mode,String fixed,boolean zip)throws Exception{
    Scan s=scan();if(!zip&&first<=s.highest)throw new IOException("Номер занят или ниже максимума в папке. Пересчитайте номера. Максимум: "+four(s.highest));buffer=new byte[1024*1024];total=weight(jobs);done=0;since=SystemClock.elapsedRealtime();reportAt=0;ArrayList<Uri> made=new ArrayList<Uri>();String zipName="Osmo_"+four(first)+"-"+four(first+jobs.size()-1)+".zip";
    try{ZipOutputStream z=null;if(zip){Uri u=make(s,zipName,"application/zip",made);z=new ZipOutputStream(new BufferedOutputStream(output(u),262144));z.setLevel(0);}
      try{for(int i=0;i<jobs.size();i++){Item x=jobs.get(i);String stem=base(x,mode,fixed,first+i);long bytes=-1;for(String ext:new String[]{"MP4","LRF"}){check();String name=stem+"."+ext,label=(i+1)+" / "+jobs.size()+"   •   "+name;report(label,true);long n;
          if(zip){z.putNextEntry(new ZipEntry(name));n=copy(x,z,label);z.closeEntry();}
          else{Uri u=make(s,name,ext.equals("MP4")?"video/mp4":"application/octet-stream",made);OutputStream out=output(u);try{n=copy(x,out,label);}finally{out.close();}long actual=meta(u).size;if(actual>=0&&actual!=n)throw new IOException("Не совпал размер: "+name);}
          if(bytes>=0&&bytes!=n)throw new IOException("Размеры пары различаются");bytes=n;
        }if(!zip){made.clear();commit(first+i,1,true);}}
      }finally{if(z!=null)z.close();}
      if(zip){made.clear();commit(first+jobs.size()-1,jobs.size(),false);}
    }catch(Exception e){int left=0;for(Uri u:made){try{if(!DocumentsContract.deleteDocument(cr,u))left++;}catch(Exception ignore){left++;}}if(left>0)throw new IOException(error(e)+". Проверь незавершённые файлы: "+left);throw e;}
    ui(new Runnable(){public void run(){progress.setIndeterminate(false);progress.setProgress(1000);}});return "100% • "+(zip?zipName+" — распакуй архив":"Готовых пар: "+jobs.size())+"\nЗаписано данных: "+size(done);
  }
  Bitmap icon(int n){Bitmap b=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.scale(n/512f,n/512f);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(BG);c.drawRoundRect(new RectF(0,0,512,512),112,112,p);c.save();c.rotate(-9,256,256);p.setColor(CARD);c.drawRoundRect(new RectF(64,130,448,393),56,56,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(19);p.setShader(new LinearGradient(70,95,416,410,MINT,0xff508aff,Shader.TileMode.CLAMP));c.drawRoundRect(new RectF(64,130,448,393),56,56,p);c.drawCircle(310,244,115,p);p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(BG);c.drawCircle(310,244,104,p);p.setColor(MINT);Path path=new Path();path.moveTo(279,181);path.lineTo(279,307);path.lineTo(380,244);path.close();c.drawPath(path,p);p.setColor(0xffff6565);c.drawCircle(120,326,17,p);c.restore();p.setColor(BG);c.drawCircle(396,391,82,p);p.setColor(MINT);c.drawCircle(396,391,68,p);p.setColor(BG);p.setStrokeWidth(19);p.setStrokeCap(Paint.Cap.ROUND);c.drawLine(363,391,429,391,p);c.drawLine(396,358,396,424,p);return b;}
}
