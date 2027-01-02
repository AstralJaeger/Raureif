# Taking pictures

[Developer wiki](README.md)

The pictures in the README, on the website and in the guide are not made by hand. The project `pictures` starts the real game with all mods, goes through scenes by itself, and takes them. So they always show the version that exists, and each of them has a check that fails if the effect is gone. It is also a test for the screen, which no server can do.

**Do not start it on a computer that somebody uses,** because it opens the game and closes it again. Push to a branch and start `pictures.yml` by hand for it. The pictures and a report are attached to the run for 14 days. If one scene fails, the others are still taken, and the run fails at the end. With `scenes`, a run only takes those that you name, such as `bridge,wall`. Those that begin with `create-` are taken in [a game with Create](#with-create).

## Publish them

They are in no folder of the repository. If you ask for it with `publish`, a run on `main` with all scenes puts them into a pre-release. Then:

1. Add the title picture of the README to it, [see below](#the-title-picture-of-the-readme). It can be the last one.
2. Run `website/take-pictures.sh pictures-NUMBER`. It writes the name of the pre-release and the hash of each picture into `website/pictures.txt`, and the name into the pages of the guide. It then tells you which pages do not show a new picture yet.
3. For the README, change the number in its links by hand.

On GitHub, the pages link to the files of the pre-release. The website has copies of its own, because it loads nothing from another server. Photos become smaller there. Menus stay as they are, and a browser only loads them when somebody scrolls to them.

`./gradlew checkWiki` fails if a page shows a picture that is not in `website/pictures.txt`, one of another pre-release, or one without a text for those who cannot see it. It also fails if a recipe has no picture in the guide.

**For a new picture,** write `missing` and its name into `website/pictures.txt`, such as `missing recipe-glut-fan.png`. Only `main` can publish it, so the check waits until `take-pictures.sh` has found it. That script only looks for what is in the list. From then on, the guide must show each recipe.

## Recipes and menus in the guide

They are PNG files, cut to the window, in which a pixel of the game is exactly two pixels wide.

- **Recipes:** the scene `recipes` asks the game for all recipes of our mods, and `create-recipes` for those of Brücke Create. So a new recipe needs no work here. Each one lies in a real crafting or smithing table, and the scene fails if the table makes something else of it. The picture is called after the mod and the file: `raureif_glut:greenhouse_glass` is `recipe-glut-greenhouse-glass.png`. A recipe for another kind of table needs a few lines in `RecipeScenes`.
- **Menus with numbers:** `takeWithNumbers` puts small numbers at the parts of an open menu. It takes their places from the menu itself, so they are still right if something moves, and it fails if a part is gone. The list below the picture in the guide has the same order, which nothing can check. So if you change one, change the other.

## Add a scene

1. Write a method in `LandScenes` for natural land, or in `MeadowScenes` for something that you build, and add it to the list in `Scenes`. It gets a `Stage` and only lists steps, which run later. It must set world, date and camera itself, because the scene before it may have failed.
2. **Only show what a player can see.** Use the real rules, and only shorten the waiting. If a mod has to help with that, such as with smoke that needs hours, add a class in `<mod>/src/scene`. It is in no jar and in no other run.
3. In natural land, let `Search` find good views, with a `Taste` for what should be in the picture. A run with `scout` takes a picture of each. Choose one and write it into the scene. It stays the same from then on, although the land is not exactly the same in each new world.
4. Add a check to `Checks` that measures what the picture is for, such as how much whiter leaves are with hoarfrost. `ChecksTest` must show that it fails if the effect is missing. If you need a picture only to compare, use `takeToCompare`.
5. For the text of a tooltip or of the goggles of Create, `takeTooltip` takes it, and `checkTooltip` fails if a line is missing.
6. For a screen, `open` clicks on a block, and `takeScreen` takes it with everything behind it. `readWithKeyboard` goes through it with Tab, and fails if a text cannot be reached or the narrator says nothing.
7. For something that moves, `film` makes a GIF of the last seconds before and after something happens, such as a dog that shakes itself. The game runs more slowly meanwhile, so that the processor can draw all of it, and the film has the usual speed.
8. Look at the picture yourself. A check cannot say whether it is beautiful.

## With Sodium and shaders

`pictures/mods.txt` names Sodium, Iris and shader packs, by the same rules as `packtest/mods.txt`. `-Pmods=sodium` takes pictures with Sodium alone, and `-Pmods=photon` with that shader pack. Read the licence of a shader pack before you show a picture with it. With shaders, checks only report what they measure.

## With Create

`-Pmods=create` starts the game with the real Create and our Brücke for it. Its scenes are in `CreateScenes`, and their names begin with `create-`. In `pictures.yml`, they have a job of their own, which only runs if you name one of them or nothing at all. The other jobs leave them out.

- **The file is the same as in `packtest/mods.txt`,** or Gradle stops. So change both lines together.
- **Leave out `-PwithoutBruecken`** for this set.
- **`CreateScenes` names no class of Create,** because the project is also built without it. Blocks and items have their IDs.
- **Do not change a machine of Create with `/data merge`.** It forgets its shaft then and stands still. Set its values when you place it, with `/setblock`.

At the end of each run, the log is searched for missing models and textures, and for errors of our mods. What Create itself has forgotten does not count.

## The title picture of the README

It is the only one there that GitHub does not make, because shaders need a real graphics card. Three of its slices are with Photon. The blizzard is without it, because Photon does not show its fog. The `title.jpg` of each run on GitHub is another one, of the landscape without shaders. To make the one for the README again, on a computer that nobody uses:

1. Run `./gradlew -PwithoutBruecken :pictures:runPictures -Pmods=photon -Pscenes=forest-village`, and then the same without `-Pmods=photon`. Each one opens the game and closes it again. Do not change the camera in between, or the slices do not fit together.
2. Run `./gradlew -PwithoutBruecken :pictures:mixedTitle`. It does not start the game. `title-village.jpg` is then in `pictures/build/title`. On a screen with twice as many pixels, there is also `title-village-large.jpg`.
3. Put the [logo](../../logo/README.md) over the large one, for example with ImageMagick. The layers only fit to that size, so this needs a screen with twice as many pixels. The second picture is the preview that GitHub shows for links. The maintainer uploads it in the settings of the repository.

   ```
   magick pictures/build/title/title-village-large.jpg logo/title-layer-readme.png -composite -quality 92 pictures/build/title/title-readme.jpg
   magick pictures/build/title/title-village-large.jpg logo/title-layer-preview.png -composite -resize 50% -quality 90 pictures/build/title/title-preview.jpg
   ```
4. Look at it, and add it by hand to the pre-release with the other pictures: `gh release upload pictures-NUMBER pictures/build/title/title-readme.jpg`.
