package de.funnymod.teleport;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import de.funnymod.FunnyMod;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.NbtTagArgument;
import net.minecraft.server.dialog.action.CommandTemplate;
import net.minecraft.server.dialog.action.ParsedTemplate;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.core.*;
import net.minecraft.network.chat.*;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.server.dialog.*;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.*;
import net.minecraft.tags.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Server-owned mouse targets: clients never supply a destination coordinate. */
public final class PadMenu {
    public static final String TITLE="dialog.funnymod.teleporter";
    private static final String CMD="funnymap";
    private static final int W=23,H=11,MAX_ZOOM=10;
    private static final FontDescription FONT=new FontDescription.Resource(FunnyMod.id("map"));
    private static final Map<UUID,Menu> ACTIVE=new HashMap<>();
    private static final Set<UUID> SUPPRESS_UNTIL_LEAVE=new HashSet<>();
    private static int sequence;
    private record Pin(BlockPos pos, boolean edge, int arrow) {}
    private static final class Menu {
        final ServerLevel originWorld; final BlockPos origin; ServerLevel view; final PadAtlas.View atlas;
        int x,z,zoom=2,revision,lastZoom=-1; final List<Runnable> actions=new ArrayList<>();
        boolean editing;
        Menu(ServerLevel world,BlockPos pos){originWorld=view=world;origin=pos.immutable();atlas=new PadAtlas.View(world);center(pos);}
        void center(BlockPos pos){x=pos.getX();z=pos.getZ();}
        ClickEvent action(Runnable r){int i=actions.size();actions.add(r);return new ClickEvent.RunCommand("/"+CMD+" click "+revision+" "+i);}
        void refresh(){revision=++sequence;actions.clear();editing=false;}
    }
    static void initialize(){
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,env)->dispatcher.register(Commands.literal(CMD)
                .then(Commands.literal("click").then(Commands.argument("revision",IntegerArgumentType.integer()).then(Commands.argument("button",IntegerArgumentType.integer(0)).executes(ctx->{
                    var p=ctx.getSource().getPlayerOrException();var m=current(p);int i=IntegerArgumentType.getInteger(ctx,"button");
                    if(m==null || m.revision!=IntegerArgumentType.getInteger(ctx,"revision") || i>=m.actions.size())return 0;
                    m.actions.get(i).run();return 1;
                }))))
                .then(Commands.literal("name").then(Commands.argument("revision",IntegerArgumentType.integer()).then(Commands.argument("value",NbtTagArgument.nbtTag()).executes(ctx->{
                    var p=ctx.getSource().getPlayerOrException();var m=current(p);
                    if(m==null || !m.editing || m.revision!=IntegerArgumentType.getInteger(ctx,"revision"))return 0;
                    var value=NbtTagArgument.getNbtTag(ctx,"value").asString();if(value.isEmpty())return 0;
                    String name=value.get().strip();if(name.length()>PadAtlas.NAME_LIMIT || name.chars().anyMatch(Character::isISOControl))return 0;
                    PadAtlas.rename(m.originWorld,m.origin,name);render(p,m);return 1;
                }))))
                .then(Commands.literal("zoom").then(Commands.argument("step",IntegerArgumentType.integer(-1,1)).executes(ctx->{
                    var p=ctx.getSource().getPlayerOrException();var m=current(p);if(m==null)return 0;
                    zoom(p,m,IntegerArgumentType.getInteger(ctx,"step"));return 1;
                })))));
        ServerTickEvents.END_SERVER_TICK.register(server->{for(var player:server.getPlayerList().getPlayers()){
            UUID id=player.getUUID();
            var under=player.blockPosition().below();var m=ACTIVE.get(id);
            boolean onPad=standing(player,under);
            
            // Track visited chunks for discovered area overlay
            if(player.level() instanceof ServerLevel world) {
                PadAtlas.trackVisited(world, player);
            }
            
            if(!onPad)SUPPRESS_UNTIL_LEAVE.remove(id);
            if(m!=null && (m.originWorld!=player.level() || !standing(player,m.origin))){ACTIVE.remove(id);m=null;}
            if(m==null && onPad && !SUPPRESS_UNTIL_LEAVE.contains(id))open(player,under);
        }});
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{
            ACTIVE.remove(handler.player.getUUID());SUPPRESS_UNTIL_LEAVE.remove(handler.player.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{ACTIVE.clear();SUPPRESS_UNTIL_LEAVE.clear();});
    }
    static boolean standing(ServerPlayer p,BlockPos pos){return p.isAlive() && !p.isSpectator() && !p.isPassenger()
            && p.blockPosition().below().equals(pos) && Math.abs(p.getY()-pos.getY()-1)<0.075 && p.level().getBlockState(pos).is(TeleportPad.BLOCK);}
    private static Menu current(ServerPlayer p){var m=ACTIVE.get(p.getUUID());return m!=null && m.originWorld==p.level() && standing(p,m.origin)?m:null;}
    static void open(ServerPlayer p,BlockPos pos){var m=new Menu(p.level(),pos);ACTIVE.put(p.getUUID(),m);PadAtlas.record(p.level(),pos);render(p,m);}
    private static void zoom(ServerPlayer p,Menu m,int step){int next=Math.clamp(m.zoom+step,0,MAX_ZOOM);
        if(next==m.zoom || p.tickCount-m.lastZoom<2)return;m.lastZoom=p.tickCount;m.zoom=next;render(p,m);}
    private static void editName(ServerPlayer p,Menu m){
        m.refresh();m.editing=true;
        var input=new Input("name",new TextInput(220,Component.literal("Name"),true,PadAtlas.name(m.originWorld,m.origin),PadAtlas.NAME_LIMIT,Optional.empty()));
        var common=new CommonDialogData(Component.literal("Wegpunkt benennen"),Optional.empty(),true,false,DialogAction.CLOSE,
                List.of(new PlainMessage(Component.literal("Standort: "+PadAtlas.coordinates(m.origin)+"\nLeer lassen für den Koordinatennamen."),260)),List.of(input));
        String command="/"+CMD+" name "+m.revision+" \"$(name)\"";
        var template=ParsedTemplate.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,new com.google.gson.JsonPrimitive(command)).getOrThrow();
        var save=new ActionButton(new CommonButtonData(Component.literal("Speichern"),110),Optional.of(new CommandTemplate(template)));
        var cancel=button("Abbrechen",110,m.action(()->render(p,m)));
        p.openDialog(Holder.direct(new MultiActionDialog(common,List.of(save),Optional.of(cancel),1)));
    }
    private static ActionButton button(String text,int width,ClickEvent event){return new ActionButton(new CommonButtonData(Component.literal(text),width),Optional.of(new StaticAction(event)));}
    private static ActionButton close(Menu m,ServerPlayer p){return button("Schließen",100,m.action(()->{
        UUID id=p.getUUID();ACTIVE.remove(id);SUPPRESS_UNTIL_LEAVE.add(id);
        p.connection.send(ClientboundClearDialogPacket.INSTANCE);
    }));}
    private static void dialog(ServerPlayer p,Component body,List<ActionButton> buttons,int columns,Menu m){
        var common=new CommonDialogData(Component.translatableWithFallback(TITLE,"Teleporterkarte"),Optional.empty(),true,false,DialogAction.CLOSE,List.of(new PlainMessage(body,300)),List.of());
        p.openDialog(Holder.direct(new MultiActionDialog(common,buttons,Optional.of(close(m,p)),columns)));
    }
    private static MutableComponent glyph(char c,int rgb){return Component.literal(String.valueOf(c)).withStyle(s->s.withFont(FONT).withColor(rgb));}
    private static void render(ServerPlayer p,Menu m){
        m.refresh();m.atlas.beginRender(); int step=1<<m.zoom;var buckets=new HashMap<Integer,List<Pin>>();
        for(long key:PadAtlas.pads(m.view)){
            var pos=BlockPos.of(key);int dx=pos.getX()-m.x,dz=pos.getZ()-m.z;
            double gx=dx/(2.0*step),gz=dz/(2.0*step);double factor=Math.max(Math.abs(gx)/(W/2),Math.abs(gz)/(H/2));
            boolean edge=factor>1;int col=W/2+(int)Math.round(gx/Math.max(1,factor)),row=H/2+(int)Math.round(gz/Math.max(1,factor));
            int angle=Math.floorMod((int)Math.round(Math.atan2(gz,gx)*4/Math.PI),8);
            buckets.computeIfAbsent(row*W+col,k->new ArrayList<>()).add(new Pin(pos,edge,angle));
        }
        var map=Component.empty();var view=m.atlas;
        for(int r=0;r<H;r++){
            for(int c=0;c<W;c++){
                var pins=buckets.get(r*W+c);
                if(pins!=null){var pin=pins.getFirst();boolean home=m.view==m.originWorld && pin.pos.equals(m.origin);
                    char symbol=pins.stream().allMatch(Pin::edge)?(char)(0xe102+pin.arrow):pins.size()>1?'\ue10b':home?'\ue10a':'\ue101';
                    String tip=pins.size()>1?pins.size()+" Teleporter · auswählen":(pin.edge?"Karte zentrieren: ":home?"Dein Standort: ":"Reisen: ")+PadAtlas.name(m.view,pin.pos);
                    var click=m.action(()->{if(pins.size()>1)choose(p,m,pins,0);else select(p,m,pin);});
                    map.append(glyph(symbol,home?0x65efbd:0xffcf60).withStyle(s->s.withHoverEvent(new HoverEvent.ShowText(Component.literal(tip))).withClickEvent(click)));continue;
                }
                
                // Check if this area has been discovered (visited chunks)
                int x=m.x+((c-W/2)*2)*step;
                int z=m.z+(r-H/2)*2*step;
                int chunkX=x>>4,chunkZ=z>>4;
                boolean isDiscovered=PadAtlas.isChunkVisited(m.view,chunkX,chunkZ);
                
                // Two half-height samples per column, using vanilla map colours from real blocks.
                for(int half=0;half<2;half++){
                    int sampleX=m.x+((c-W/2)*2+half)*step,sampleZ=m.z+(r-H/2)*2*step;
                    int rgb=view.rgb(sampleX,sampleZ,step);
                    
                    // Dim unvisited areas to gray/black
                    if(!isDiscovered){
                        rgb=0x2a2a2a; // Dark gray for undiscovered
                    }
                    
                    map.append(glyph('\ue110',rgb)).append(glyph('\ue112',0xffffff))
                            .append(glyph('\ue111',rgb));
                }
            }
            map.append("\n");
        }
         map.append(Component.literal("Norden ↑ · "+m.view.dimension().identifier().getPath()+" · Zoom "+(MAX_ZOOM-m.zoom+1)+"/11\n"+"Mitte X/Z: "+m.x+" / "+m.z+" · Breite: "+W*2*step+" Blöcke\nGold: Ziel · Pfeil: ansehen · Grau: nicht erfasst · Dunkles: unbesucht\n"
                 +(view.hasAbyssOpening()?" · Lila: Abyss-Mund":"")));
        var buttons=new ArrayList<ActionButton>();
        map.append("\nDein Wegpunkt: "+PadAtlas.name(m.originWorld,m.origin));
        buttons.add(button("+ Näher",85,m.action(()->zoom(p,m,-1))));buttons.add(button("− Weiter",85,m.action(()->zoom(p,m,1))));
        buttons.add(button("Zentrum",85,m.action(()->{m.center(m.origin);render(p,m);})));
        buttons.add(button("Benennen",85,m.action(()->editName(p,m))));
        dialog(p,map,buttons,3,m);
    }
    private static void choose(ServerPlayer p,Menu m,List<Pin> pins,int page){
        m.refresh();var buttons=new ArrayList<ActionButton>();int end=Math.min(pins.size(),(page+1)*8);
        for(int i=page*8;i<end;i++){var pin=pins.get(i);buttons.add(button((pin.edge?"Ansehen: ":"Ziel: ")+PadAtlas.name(m.view,pin.pos),190,m.action(()->select(p,m,pin))));}
        if(page>0)buttons.add(button("← Zurückblättern",150,m.action(()->choose(p,m,pins,page-1))));
        if(end<pins.size())buttons.add(button("Weiterblättern →",150,m.action(()->choose(p,m,pins,page+1))));
        buttons.add(button("Zur Karte",150,m.action(()->render(p,m))));dialog(p,Component.literal("Mehrere Steine an dieser Kartenposition"),buttons,1,m);
    }
    private static void select(ServerPlayer p,Menu m,Pin pin){
        if(pin.edge){m.center(pin.pos);render(p,m);return;}
        var pos=pin.pos;var world=m.view;
        if(!PadAtlas.pads(world).contains(pos.asLong()) || !world.getBlockState(pos).is(TeleportPad.BLOCK)){
            PadAtlas.change(world,pos,false);p.sendSystemMessage(Component.literal("Dieser Teleporter wurde entfernt."));render(p,m);return;}
        if(world==m.originWorld && pos.equals(m.origin)){render(p,m);return;}
        if(!safeLanding(p,world,pos))return;
        p.connection.send(ClientboundClearDialogPacket.INSTANCE);
        travel(p,world,pos);
    }
    static boolean safeLanding(ServerPlayer p,ServerLevel world,BlockPos pos){
        var feet=pos.above();var box=p.getBoundingBox().move(pos.getX()+0.5-p.getX(),feet.getY()-p.getY(),pos.getZ()+0.5-p.getZ());
        if(!world.getWorldBorder().isWithinBounds(pos) || !world.noCollision(null,box) || !world.getFluidState(feet).isEmpty() || !world.getFluidState(feet.above()).isEmpty()
                || world.getBlockState(feet).is(BlockTags.FIRE) || world.getBlockState(feet.above()).is(BlockTags.FIRE)){
            p.sendSystemMessage(Component.literal("Über dem Zielstein ist kein sicherer Platz."));return false;}
        return true;
    }
    /**
     * Teleports the player to the target location, bringing along:
     * - All passengers (mobs riding on the player)
     * - All leashed mobs (mobs connected via lead)
     * 
     * For leashed mobs, we temporarily remove the leash, teleport the mob,
     * then re-attach the leash to the player at the destination.
     */
    static boolean travel(ServerPlayer p,ServerLevel world,BlockPos pos){
        de.funnymod.FunnyMod.LOGGER.info("[PadMenu] {} teleportiere zu {} {} {} in Welt {}", 
            p.getName().getString(), pos.getX(), pos.getY(), pos.getZ(), world.dimension().identifier());
        
        // Collect passengers (mobs riding on the player)
        var passengers = new java.util.ArrayList<Entity>(p.getPassengers());
        
        // Find all leashed mobs (mobs leashed to this player)
        var leashedMobs = new java.util.ArrayList<Entity>();
        var level = p.level();
        
        // Search for leashed mobs in a 32-block radius (vanilla leash scan area)
        var scanArea = net.minecraft.world.phys.AABB.ofSize(p.position(), 32, 32, 32);
        for(Entity entity : level.getEntities(null, scanArea)){
            if(entity instanceof net.minecraft.world.entity.Leashable leashable){
                if(leashable.getLeashHolder() == p){
                    leashedMobs.add(entity);
                }
            }
        }
        
        de.funnymod.FunnyMod.LOGGER.info("[PadMenu] Found {} passengers, {} leashed mobs", 
            passengers.size(), leashedMobs.size());
        
        var feet=pos.above();
        boolean success = p.teleportTo(world,pos.getX()+0.5,feet.getY(),pos.getZ()+0.5,Set.of(),p.getYRot(),p.getXRot(),true);
        
        de.funnymod.FunnyMod.LOGGER.info("[PadMenu] Teleport {}: {} {} {} -> {} {} {}",
            success ? "erfolgreich" : "fehlgeschlagen", 
            p.getBlockX(), p.getBlockY(), p.getBlockZ(),
            pos.getX(), pos.getY(), pos.getZ());
        
        if(success){
            // Teleport passengers along with the player
            // Note: Entity.teleport() handles passenger teleportation automatically
            for(Entity passenger : passengers) {
                passenger.teleportTo(world, pos.getX()+0.5, feet.getY(), pos.getZ()+0.5, Set.of(), p.getYRot(), p.getXRot(), true);
            }
            
            // Teleport leashed mobs and re-attach leads
            for(Entity mob : leashedMobs) {
                if(mob instanceof net.minecraft.world.entity.Leashable leashable){
                    // Store the fact that this mob was leashed to us
                    boolean wasLeashed = leashable.isLeashed();
                    
                    // Remove leash temporarily
                    if(wasLeashed){
                        leashable.dropLeash();
                    }
                    
                    // Teleport the mob to the destination
                    mob.teleportTo(world, pos.getX()+0.5, feet.getY(), pos.getZ()+0.5, Set.of(), p.getYRot(), p.getXRot(), true);
                    
                    // Re-attach the leash to the player at the new location
                    if(wasLeashed){
                        leashable.setLeashedTo(p, true);
                    }
                }
            }
            
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;ACTIVE.put(p.getUUID(),new Menu(world,pos));
            return true;
        }
        return false;
    }
}
