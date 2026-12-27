import studio.hvoya.sorter.plan.*;
import java.util.*;
public class V2 {
 record Up(long at,int cell,int state,int[] pk,int[] pc,int hk,int hc){}
 record Down(long at,int type,int cell,int[] k,int[] c,int hk,int hc,int state){}
 static class Box{int[] k,c;int hk=-1,hc; Box(int[]k,int[]c){this.k=k.clone();this.c=c.clone();}
  Cells cells(List<Kind> ks){return new Cells(ks,k,c,(i,x)->true).held(hk,hc);}
  void click(List<Kind> ks,int i){Cells x=cells(ks);x.click(i);for(int j=0;j<k.length;j++){k[j]=x.kind(j);c[j]=x.count(j);}hk=x.heldKind();hc=x.heldCount();}}
 static class Net implements ClickRunner.Window{
  List<Kind> ks;Box cl,sv,remote;int cs,ss,lag,jitter,cancel;long now,lastUp,lastDown;Random r;
  Deque<Up> up=new ArrayDeque<>();Deque<Down> down=new ArrayDeque<>();
  public boolean valid(){return true;} public Cells read(){return cl.cells(ks);} public int playerClicks(){return 0;}
  public void shiftClick(int i){}
  public void leftClick(int i){cl.click(ks,i);long at=Math.max(lastUp,now+lag+r.nextInt(jitter+1));lastUp=at;up.add(new Up(at,i,cs,cl.k.clone(),cl.c.clone(),cl.hk,cl.hc));}
  void send(int type,int cell){long at=Math.max(lastDown,now+lag+r.nextInt(jitter+1));lastDown=at;down.add(new Down(at,type,cell,sv.k.clone(),sv.c.clone(),sv.hk,sv.hc,type==2?ss:++ss));}
  void full(){send(0,0);remote=new Box(sv.k,sv.c);remote.hk=sv.hk;remote.hc=sv.hc;}
  void changes(){for(int i=0;i<sv.k.length;i++)if(sv.k[i]!=remote.k[i]||sv.c[i]!=remote.c[i]){send(1,i);remote.k[i]=sv.k[i];remote.c[i]=sv.c[i];}
   if(sv.hk!=remote.hk||sv.hc!=remote.hc){send(2,0);remote.hk=sv.hk;remote.hc=sv.hc;}}
  void step(){now++;
   while(!up.isEmpty()&&up.peek().at<=now){Up m=up.poll();boolean stale=m.state!=ss;
    if(cancel>0&&r.nextInt(8)==0){cancel--;full();continue;}
    sv.click(ks,m.cell);remote=new Box(m.pk,m.pc);remote.hk=m.hk;remote.hc=m.hc;
    if(stale)full();else changes();}
   while(!down.isEmpty()&&down.peek().at<=now){Down d=down.poll();
    if(d.type==0){cl=new Box(d.k,d.c);cl.hk=d.hk;cl.hc=d.hc;cs=d.state;}
    else if(d.type==1){cl.k[d.cell]=d.k[d.cell];cl.c[d.cell]=d.c[d.cell];cs=d.state;}
    else{cl.hk=d.hk;cl.hc=d.hc;}}
  }
 }
 public static void main(String[] a){
  Random r=new Random(11);int runs=0,desync=0,held=0,heldWithRoom=0,noRoom=0,unsaid=0;String ex=null;
  for(int it=0;it<200000;it++){
   int part=2+r.nextInt(27),n=part+r.nextInt(10),nk=1+r.nextInt(6);List<Kind> ks=new ArrayList<>();
   for(int i=0;i<nk;i++)ks.add(new Kind(i,"n"+i,new int[]{1,16,64}[r.nextInt(3)]));
   int[] k=new int[n],c=new int[n];double fill=r.nextInt(4)==0?.95:r.nextDouble();
   for(int i=0;i<n;i++){k[i]=-1;if(r.nextDouble()<fill){k[i]=r.nextInt(nk);c[i]=1+r.nextInt(ks.get(k[i]).max());}}
   boolean[] in=new boolean[n],pin=new boolean[n];for(int i=0;i<n;i++){in[i]=i<part;pin[i]=i>=part;}
   Cells start=new Cells(ks,k,c,(i,x)->true);var plan=SortPlanner.plan(start,pin,SortOrder.values()[r.nextInt(3)]);if(plan.isEmpty())continue;runs++;
   Net net=new Net();net.ks=ks;net.r=r;net.cl=new Box(k,c);net.sv=new Box(k,c);net.remote=new Box(k,c);
   net.lag=r.nextInt(12);net.jitter=r.nextBoolean()?0:r.nextInt(6);net.cancel=r.nextInt(3);
   boolean others=r.nextBoolean();
   int confirm=r.nextInt(4)==0?2:2*(net.lag+net.jitter)+2;
   var run=ClickRunner.sort(net,start,in,java.util.stream.IntStream.range(0,n).toArray(),plan,new int[]{1,1,5}[r.nextInt(3)],r.nextInt(2)*3,confirm);
   ClickRunner.Result res=null;boolean said=false;int t=0;
   while(res!=ClickRunner.Result.END){net.step();
    if(others&&r.nextInt(12)==0&&t<100){int i=r.nextInt(n); // чужое изменение: забрали или положили
      if(net.sv.k[i]>=0){net.sv.k[i]=-1;net.sv.c[i]=0;}else{net.sv.k[i]=r.nextInt(nk);net.sv.c[i]=1;}net.changes();}
    res=run.tick();said|=res==ClickRunner.Result.NO_ROOM;t++;}
   for(int i=0;i<400;i++)net.step();
   if(!net.cl.cells(ks).sameAs(net.sv.cells(ks),all(n)))desync++;
   if(net.sv.hk>=0){held++;boolean room=false;for(int i=0;i<n;i++)if(net.sv.k[i]<0||net.sv.k[i]==net.sv.hk&&net.sv.c[i]<ks.get(net.sv.hk).max())room=true;
    if(room){heldWithRoom++;if(ex==null)ex="it="+it+" lag="+net.lag+" jit="+net.jitter+" confirm="+confirm+" others="+others+" said="+said+" clientHeld="+net.cl.hk;}else{noRoom++;if(!said)unsaid++;}}
  }
  System.out.println("runs="+runs+" desync="+desync+" serverHeld="+held+" heldWithRoom="+heldWithRoom+" noRoom="+noRoom+" unsaid="+unsaid+"\n"+ex);
 }
 static boolean[] all(int n){boolean[] a=new boolean[n];Arrays.fill(a,true);return a;}
}
