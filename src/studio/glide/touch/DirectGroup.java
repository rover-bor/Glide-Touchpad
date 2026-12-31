package studio.glide.touch;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Routing hints only. Pairing still checks the pinned identity and control grant. */
final class DirectGroup {
 private static final Pattern OWNER_NAME=Pattern.compile("DIRECT-[A-Za-z0-9]{2}-(.+)");
 enum Action { REUSE, ASK, LEAVE }
 final boolean owner;
 final String name,iface,peer;
 final int clients;

 DirectGroup(boolean owner,String name,String iface,String peer,int clients){
  this.owner=owner;this.name=name;this.iface=iface;this.peer=peer;this.clients=clients;
 }
 boolean valid(){return name!=null&&!name.isEmpty()&&iface!=null&&!iface.isEmpty();}
 boolean same(DirectGroup other){
  return valid()&&other!=null&&owner==other.owner&&name.equals(other.name)&&iface.equals(other.iface);
 }
 // Extend a foreground wait only for the same group with the selected phone still present.
 boolean stillJoinedBy(DirectGroup live,String phone){
  return owner&&same(live)&&live.clients==1&&phone!=null&&!phone.isEmpty()&&phone.equals(live.peer);
 }
 Action action(boolean receiver,boolean pinned,String expected,String previous){
  if(!valid()||owner!=receiver||clients>1)return Action.LEAVE;
  boolean known=pinned&&name.equals(previous);
  if(owner&&clients==0)return known?Action.REUSE:Action.ASK;
  if(!pinned)return Action.LEAVE;
  if(peer!=null&&!peer.isEmpty())return peer.equals(expected)?Action.REUSE:Action.LEAVE;
  if(known)return Action.REUSE;
  // ColorOS can leave the owner blank and rotate the two-character group prefix.
  // Only the client can use the full owner name as a hint for its pinned tablet.
  if(owner||expected==null||expected.isEmpty())return Action.LEAVE;
  Matcher match=OWNER_NAME.matcher(name);
  return match.matches()&&expected.equals(match.group(1))?Action.REUSE:Action.LEAVE;
 }
}
