package com.trailos.dashboard;
import org.json.JSONObject;
public final class RouteServiceTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] args)throws Exception {
        String fixture="{\"features\":[{\"geometry\":{\"type\":\"LineString\",\"coordinates\":[[0,0],[0.001,0],[0.002,0]]},\"properties\":{\"summary\":{\"distance\":222,\"duration\":24},\"segments\":[{\"steps\":[{\"type\":11,\"instruction\":\"Head east\",\"duration\":12,\"way_points\":[0,1]},{\"type\":0,\"instruction\":\"Turn <b>left</b>\",\"duration\":12,\"way_points\":[1,2]},{\"type\":10,\"instruction\":\"Arrive\",\"duration\":0,\"way_points\":[2,2]}]}]}}]}";
        RouteModel route=RouteService.parse(new JSONObject(fixture));
        check(route.points.size()==3,"coordinates");
        check(route.steps.size()==3,"steps");
        check(route.steps.get(1).instruction.equals("Turn left"),"strip markup");
        check(route.meters==222&&route.seconds==24,"units and duration");
        check(route.nextStep(0)==1,"first navigation maneuver");
        boolean rejected=false;
        try{RouteService.parse(new JSONObject(fixture.replace("[1,2]","[1,99]")));}catch(Exception e){rejected=true;}
        check(rejected,"invalid indices rejected");
        rejected=false;try{RouteService.parse(new JSONObject("{\"features\":[]}"));}catch(Exception e){rejected=true;}
        check(rejected,"empty result rejected");
        System.out.println("PASS: 7 route parsing assertions (synthetic fixture, no live API)");
    }
}
