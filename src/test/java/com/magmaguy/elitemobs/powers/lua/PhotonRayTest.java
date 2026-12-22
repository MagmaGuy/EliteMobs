package com.magmaguy.elitemobs.powers.lua;

import com.magmaguy.elitemobs.config.luapowers.premade.PhotonRayLuaConfig;
import com.magmaguy.magmacore.shaded.luaj.vm2.lib.jse.JsePlatform;
import org.junit.jupiter.api.Test;

/** Drive the installed power's callbacks with deterministic blocks, players and damage counters. */
class PhotonRayTest {
    private static void run(String scenario) {
        var lua = JsePlatform.standardGlobals();
        lua.set("power", lua.load(new PhotonRayLuaConfig().getSource(), "photon_ray.lua").call());
        lua.load("""
                local function point(x,y,z) return { x=x, y=y, z=z, world="arena" } end
                em = {create_vector=point, create_location=point}
                local function entity(x,z,player)
                  local e = {pos=point(x,0,z), is_player=player, hits=0}
                  function e:get_location() return self.pos end
                  function e:is_alive() return true end
                  function e:deal_custom_damage(amount) self.hits = self.hits + amount end
                  return e
                end
                local boss, target = entity(0.5,0.5,false), entity(6.5,0.5,true)
                function boss:set_ai_enabled(value) self.ai=value end
                local players, mobs = {target}, {}
                local trace, tasks = {}, {}
                local scans, boxes = 0, 0
                local function passable(p) return true end
                local function ready() return true end
                local function noop() end
                local ctx = {
                  state={}, boss=boss,
                  cooldowns={local_ready=ready, global_ready=ready, set_local=noop, set_global=noop},
                  scheduler={
                    run_every=function(_,interval,fn) tasks[interval]=fn return interval end,
                    cancel_task=function(_,id) tasks[id]=nil end
                  },
                  vectors={
                    get_vector_between_locations=function(a,b) return point(b.x-a.x,b.y-a.y,b.z-a.z) end,
                    normalize_vector=function(v)
                      local length=math.sqrt(v.x*v.x+v.y*v.y+v.z*v.z)
                      return point(v.x/length,v.y/length,v.z/length)
                    end
                  },
                  world={
                    is_passable_at_location=function(p) return passable(p) end,
                    spawn_particle_at_location=function(p)
                      assert(passable(p), "beam entered a solid block")
                      trace[#trace+1]=p
                    end
                  },
                  entities={
                    get_nearby_entities=function(radius,kind)
                      assert(radius == 60 and kind == "players", "unexpected broad query")
                      scans=scans+1
                      return {table.unpack(players)}
                    end,
                    get_entities_in_box=function(p,x,y,z,kind)
                      assert(x==1 and y==1 and z==1 and kind=="living")
                      boxes=boxes+1
                      local result={}
                      for _,group in ipairs({players,mobs}) do
                        for _,e in ipairs(group) do
                          if math.abs(p.x-e.pos.x)<=x and math.abs(p.y-e.pos.y)<=y and math.abs(p.z-e.pos.z)<=z then
                            result[#result+1]=e
                          end
                        end
                      end
                      return result
                    end
                  }
                }
                local function start()
                  power.on_enter_combat(ctx)
                  tasks[1](ctx)
                  assert(boss.ai == false and tasks[2])
                end
                local function frame()
                  trace={}
                  tasks[2](ctx)
                end
                """ + scenario, "photon-ray-test").call();
    }

    @Test
    void reflectsEvenWhenTheDistanceToTheBlockCenterTies() {
        run("""
                passable=function(p) return p.x>=0 and p.x<7 end
                start()
                for i=1,31 do
                  frame()
                  assert(#trace==120, "lost part of the reflected beam")
                end
                frame()
                assert(boss.ai and not tasks[2])
                """);
    }

    @Test
    void aGlancingHitKeepsTheTangentAndADiagonalCornerReflectsBothAxes() {
        run("""
                target.pos=point(6.5,0,6.5)
                passable=function(p) return p.x<1 end
                start()
                frame()
                assert(trace[2].x<trace[1].x and trace[2].z>trace[1].z)
                """);
        run("""
                target.pos=point(6.5,0,6.5)
                passable=function(p) return p.x<1 or p.z<1 end
                start()
                frame()
                assert(trace[2].x<trace[1].x and trace[2].z<trace[1].z)
                """);
    }

    @Test
    void eachPlayerContactDealsSplashDamageAndOnlyTheDamagingFramesScan() {
        run("""
                mobs={entity(7.5,0.5,false),entity(4,0.5,false)}
                players[2]=entity(6.5,1.5,true)
                start()
                for i=1,5 do frame() end
                assert(scans==1 and boxes==0 and target.hits==0)
                frame()
                assert(scans==2 and #trace==120)
                assert(target.hits==10 and players[2].hits==10)
                assert(mobs[1].hits==6 and mobs[2].hits==0)
                players[2].pos=point(6.5,0,5)
                frame()
                assert(scans==3 and target.hits==15 and players[2].hits==10)
                """);
    }

    @Test
    void splashAtTheEndOfTheBeamRespectsTheOriginalSixtyBlockRadius() {
        run("""
                target.pos=point(60.5,0,0.5)
                mobs={entity(60.75,0.5,false)}
                start()
                for i=1,6 do frame() end
                assert(target.hits>0 and mobs[1].hits==0)
                """);
    }
}
