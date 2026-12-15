package app.yingbing.pad;

/** Choose a nearby edge position without obscuring a mapped button or stick. */
final class Dock {
    final int x,y;
    Dock(int x,int y){this.x=x;this.y=y;}
    static Dock find(Layout layout,int width,int height,int size,int margin,boolean right,float vertical){
        int maxX=Math.max(margin,width-size-margin);
        int maxY=Math.max(margin,height-size-margin);
        int safe=Math.min(Math.round(.72f*size),Math.max(0,(maxY-margin)/3));
        int lo=margin+safe,hi=maxY-safe;
        int desired=Math.round(margin+(maxY-margin)*Layout.bound(vertical,0,1));
        float best=Float.POSITIVE_INFINITY;
        Dock result=null;
        for(int side=0;side<2;side++){
            int x=right==(side==0)?maxX:margin;
            for(int y=lo;y<=hi;y+=Math.max(1,size/10)){
                float score=Math.abs(y-desired)+(side==0?0:height);
                if(width>height && Math.abs(y+size*.5f-height*.5f)<size*.81f)score+=2f*height;
                if(layout!=null){
                    for(int i=0;i<Layout.COUNT;i++)if(layout.visible(i)){
                        float cx=width*layout.x[i],cy=height*layout.y[i];
                        float dx=Math.max(0,Math.abs(x+size*.5f-cx)-size*.5f);
                        float dy=Math.max(0,Math.abs(y+size*.5f-cy)-size*.5f);
                        float d=dx*dx+dy*dy;
                        float zone=size*.18f;
                        if(d<zone*zone)score+=height*60f;
                        if(i<2)zone+=Math.min(width,height)*layout.radius(i);
                        else zone+=size*.40f;
                        if(d<zone*zone)score+=height*3f;
                    }
                }
                if(score<best){result=new Dock(x,y);best=score;}
            }
        }
        return result==null?new Dock(margin,lo):result;
    }
}
