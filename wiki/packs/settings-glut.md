# Server settings of Glut

[Wiki](../README.md) | Applies to Raureif: Glut 0.1.0-alpha.2 on Minecraft 1.21.1

[Server settings](settings.md) explains where they are and how to change them.

| Setting | Meaning | Default |
| --- | --- | --- |
| `rainwater.pipeFlow` | Thousandths of a bucket that go through all connected [bamboo pipes](../guide/rainwater.md#pipes) together in each tick, from 1 to 1000. With 25, that is a bucket every 2 seconds. | `25` |
| `rainwater.freezes` | The top layer of a reservoir, and sprinklers, under the open sky [freeze](../guide/rainwater.md#in-winter) where it is 0 °C or colder by day | `true` |

- **How much crops gain from a sprinkler** is up to Wetter, with its setting [`growth.likeRain`](settings-wetter.md).
- **Performance:** pipes do nothing by themselves. Reservoirs and sprinklers do something every 10 seconds, and only where chunks are loaded. Nothing is made up for later.
