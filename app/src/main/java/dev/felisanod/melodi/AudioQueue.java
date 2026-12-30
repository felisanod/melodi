package dev.felisanod.melodi;

import java.util.List;
import java.util.function.Predicate;

/** Choose a playable item without looping indefinitely over videos in a mixed queue. */
final class AudioQueue {
    static String next(List<String> queue,String current,int direction,boolean wrap,Predicate<String> allowed){
        int size=queue.size(),index=queue.indexOf(current);
        if(size==0||(!wrap&&index<0))return null;
        if(index<0&&direction<0)index=size;
        for(int n=0;n<size;n++){
            index+=direction;
            if(!wrap&&(index<0||index>=size))break;
            index=Math.floorMod(index,size);
            String key=queue.get(index);
            if(allowed.test(key))return key;
        }
        return null;
    }
}
