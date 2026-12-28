# Rock and Stone 0.8.0 Changelog:


### Features:

- Added an ore preview screen during world generation
- Ore preview screen can show you an average sampled chunk from a given biome and displays a 3D representation of the distribution of ores in the sampled chunk, giving you a readout of what is present as well.
- The preview screen also lets you load a datapack directly to see the distributions of those values, edit/create a set of values, and save as new or overwrite the values per ore.
- The screen will grab all ores present in the game instance as well as biomes, allowing you to customize your ore distribution to your liking given your mod setup.

### Notes:

- The chunk preview cannot properly display generation from custom chunk/world generators that do not extend `NoiseBasedChunkGenerator`.
