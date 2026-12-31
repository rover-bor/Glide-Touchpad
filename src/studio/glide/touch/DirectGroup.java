package studio.glide.touch;

/** Routing hints only. Pairing still checks the pinned identity and control grant. */
final class DirectGroup {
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
 Action action(boolean receiver,boolean pinned,String expected,String previous){
  if(!valid()||owner!=receiver||clients>1)return Action.LEAVE;
  boolean known=pinned&&name.equals(previous);
  if(owner&&clients==0)return known?Action.REUSE:Action.ASK;
  if(!pinned)return Action.LEAVE;
  boolean named=peer!=null&&!peer.isEmpty();
  return (named?peer.equals(expected):known)?Action.REUSE:Action.LEAVE;
 }
}
