package com.trailos.dashboard;

/** Monotonic, sampled observations only. Never probes or changes the network. */
final class StartupMetrics {
    private long start, wifi=-1, internet=-1, play=-1, playing=-1, lossAt=-1,lastRecovery=-1;
    private boolean baseline, wasOnline;
    private int lost,recovered;
    private String reason="Activity start";
    void begin(long now,String why){start=now;reason=why;wifi=internet=play=playing=-1;suspend();}
    void suspend(){baseline=false;lossAt=-1;}
    void network(long now,boolean wifiConnected,boolean validated){
        if(wifiConnected&&wifi<0)wifi=elapsed(now);
        if(validated&&internet<0)internet=elapsed(now);
        if(baseline&&wasOnline&&!validated){lost++;lossAt=now;}
        if(baseline&&!wasOnline&&validated&&lossAt>=0){recovered++;lastRecovery=Math.max(0,now-lossAt);lossAt=-1;}
        baseline=true;wasOnline=validated;
    }
    void spotify(long now,boolean actualPlaying){if(actualPlaying&&playing<0)playing=elapsed(now);}
    void playRequested(long now){if(play<0)play=elapsed(now);}
    private long elapsed(long now){return Math.max(0,now-start);}
    private static String seconds(long ms){return ms<0?"Not observed":String.format(java.util.Locale.ROOT,"%.1f s",ms/1000.0);}
    String report(){return "Timing from: "+reason+"\nWi-Fi connected: "+seconds(wifi)+" | Internet validated: "+seconds(internet)
        +"\nSpotify Play requested: "+seconds(play)+" | Spotify playing: "+seconds(playing)
        +"\nForeground network losses: "+lost+" | matched recoveries: "+recovered+" | last recovery: "+seconds(lastRecovery)
        +"\nSample interval ~1.5 s while dashboard is active; not ignition timing.\n";}
}
