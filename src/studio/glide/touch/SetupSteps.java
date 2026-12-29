package studio.glide.touch;

/** Derive the next action from actual device state, not completed screens. */
final class SetupSteps {
 enum Step {
  WIFI, LOCATION, NEARBY, ACCESSIBILITY, START, WAIT, PREVIEW, CONNECTED,
  UNSUPPORTED, UPDATE, NETWORK, DEBUG, PAIR, STARTING, ENABLE, TRUST, FIX, READY
 }
 boolean wifi,location,nearby,accessibility,active,linked,preview,trusted;
 boolean supported,offered,network,paired,enabled,busy,ready,error;
 // Some vendor ROMs don't expose global settings to apps. Unknown (-1)
 // must not strand someone who can still use the normal pairing form.
 int wireless=-1;
 Step basic(){
  if(linked)return preview?Step.PREVIEW:Step.CONNECTED;
  if(active)return Step.WAIT;
  if(!wifi)return Step.WIFI;
  if(!location)return Step.LOCATION;
  if(!nearby)return Step.NEARBY;
  if(!accessibility)return Step.ACCESSIBILITY;
  return Step.START;
 }
 Step mac(){
  if(!supported)return Step.UNSUPPORTED;
  if(linked&&!offered)return Step.UPDATE;
  if(ready&&trusted&&linked&&!preview&&enabled&&paired&&accessibility)return Step.READY;
  if(!wifi)return Step.WIFI;
  if(!network)return Step.NETWORK;
  if(wireless==0)return Step.DEBUG;
  if(busy&&!ready)return Step.STARTING;
  if(!paired)return Step.PAIR;
  if(!enabled)return Step.ENABLE;
  if(error&&!ready)return Step.FIX;
  if(linked&&(!trusted||preview))return Step.TRUST;
  if(!linked)return basic();
  return Step.STARTING;
 }
}
