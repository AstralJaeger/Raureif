# Changing what the game does

[Developer wiki](README.md)

Raureif runs next to hundreds of other mods, and many of them want to change the same place as you. The question is not only how to do something, but how to do it so that the others can still do theirs.

## From the best way to the last one

1. **Data.** A tag, a data map, a recipe. Packs can change it, and nothing can crash.
2. **An event of NeoForge.** Others see it, and can say no.
3. **An own event or a query in our API,** if other mods need to have a say.
4. **A mixin,** if there is no event. It changes the code of the game itself.

Before you write a mixin, search the events of NeoForge once more, and write into its Javadoc that there is none. Somebody will be glad to know when the next version has one.

## Events

**The priority says what you want.**

| You want to | Priority |
| --- | --- |
| Forbid or change something, after everybody else had the chance to | `LOW` |
| Only know how it ended | `LOWEST`, or the event that comes afterwards |
| See it before others change it | `HIGHEST`, with a comment that says why |

**Do not do more than you have said.** If a crop must not grow, stop this one attempt. Do not set the block yourself, because then the mod that wanted to add a second harvest never hears of it.

## Mixins

All mixins of Raureif are **optional**. If another mod has changed the same method, and ours finds no place in it, the game starts anyway and one feature is missing. A mixin that insists on its place would crash the game, and the player would have to find out which of 300 mods it was.

```json
{
  "required": false,
  "plugin": "io.github.astraljaeger.raureif.wetter.platform.FarmlandMixinPlugin",
  "injectors": { "defaultRequire": 0 }
}
```

But "optional" alone is a trap: a feature then disappears and nobody knows. So each of these files, except for that of Weite, has a **plugin** that looks afterwards whether the change is really in the class. Weite looks whether the land of a new world was really stretched. If something is missing, the log says in plain words what will be missing: "Water will freeze as in the normal game, because another mod has changed ServerLevel.tickPrecipitation."

A whole mixin looks like this. It is from Wetter, and lets dry fields dry out faster in a heatwave:

```java
/** Lets farmland without water dry faster in a heatwave. There is no event for this. */
@Mixin(FarmBlock.class)
abstract class FarmBlockMixin {
    @WrapOperation(
            method = "randomTick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean raureif_wetter$dryFaster(
            ServerLevel level, BlockPos pos, BlockState after, int flags, Operation<Boolean> original) {
        return original.call(level, pos, Heatwave.dryFaster(level, pos, after), flags);
    }
}
```

- **One line, and the rest in a normal class.** A mixin cannot be debugged well and cannot be tested alone. `Heatwave.dryFaster` can.
- **Wrap, never replace.** `@WrapOperation`, `@ModifyReturnValue` and `@ModifyExpressionValue` can be used by several mods at the same place. `@Redirect` and `@Overwrite` cannot, so we do not use them.
- **Put the ID of the mod before the name,** so that two mods never have the same method by accident.
- **If two mixins only make sense together, check both.** Snow would otherwise come from the game and from us. `GroundMixinPlugin` shows how: if one is missing, both features are off, and all is as in the normal game.
- **Being switched off must look like not being installed.** The first thing behind a mixin is the question whether it is on, and if not, the value of the game goes back unchanged.

## Blocks

Changing a block tells its neighbours, and they tell theirs. In a base with machines, this can start things that nobody wanted. So think about the flags of `setBlock`. Zeit, snow and ice tell only the clients: `UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE`. So no observer fires, no sand falls, and nothing breaks that only stays because nobody has touched it. Animals still have to learn that their way is different now. `GroundBlocks` of Wetter collects that and tells them once at the end of the tick, because asking all of them for each block takes longer than everything else.

**Ask for a property before you use it.** A block of another mod may extend a class of the game and still miss a property, and `getValue` then throws in the middle of a tick. `dryFaster` asks with `hasProperty`, because farmland of other mods exists.

## The screen

- All code for the client is in classes that the server never touches, which begin in `<Name>Client`. The game tests run on a real server, so they find a mistake at once.
- **Never show what the server has not said.** If the client has not heard anything yet, show nothing.
- **Try it with Sodium.** It draws the world in its own way. Hoarfrost looked right in the normal game, and had holes next to Sodium. `-Pmods=sodium` [takes pictures](taking-pictures.md) with it.

*Left on purpose:* some shader packs draw their own fog and ignore ours, so a blizzard hardly limits the sight with them. We do not fight that. It would be a race against each shader pack, and the wiki says it in two sentences instead.
