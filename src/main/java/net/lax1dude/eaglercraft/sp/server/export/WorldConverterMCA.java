/*
 * Copyright (c) 2022-2024 lax1dude, ayunami2000. All Rights Reserved.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 * IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT,
 * INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT
 * NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
 * PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 * WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * 
 */

package net.lax1dude.eaglercraft.sp.server.export;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.lax1dude.eaglercraft.EaglerInputStream;
import net.lax1dude.eaglercraft.EaglerOutputStream;
import net.lax1dude.eaglercraft.internal.vfs2.VFile2;
import net.lax1dude.eaglercraft.sp.server.EaglerChunkLoader;
import net.lax1dude.eaglercraft.sp.server.EaglerIntegratedServerWorker;
import net.lax1dude.eaglercraft.sp.server.EaglerSaveFormat;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeProvider;
import net.minecraft.world.biome.BiomeProviderSingle;
import net.minecraft.world.chunk.storage.ChunkLoader;
import net.minecraft.world.chunk.storage.RegionFile;
import net.minecraft.world.storage.WorldInfo;
import net.peyton.eagler.fs.FileUtils;
import net.peyton.eagler.fs.WorldsDB;
import net.minecraft.init.Biomes;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

public class WorldConverterMCA {

        private static final Logger logger = LogManager.getLogger("WorldConverterMCA");

        /** DogeHax: entities read from entities/r.*.mca files of an imported
         *  modern world, keyed "dim:chunkX,chunkZ" - merged into the matching
         *  chunk right before the 26.4 chunk conversion. */
        private static final java.util.Map<String, NBTTagList> dogehaxEntityChunks = new HashMap<>();

        /** The dimension id a zip path belongs to ("DIM1/..." = 1, "DIM-1/..." = -1).
         *  Accepts both full zip paths ("World/DIM1/entities/r.0.0.mca") and
         *  prefix-stripped ones ("DIM1/entities/r.0.0.mca"). */
        private static int dogeDimOf(String fileName) {
                String fn = fileName.toLowerCase();
                boolean end = fn.startsWith("dim1/") || fn.contains("/dim1/");
                boolean nether = fn.startsWith("dim-1/") || fn.contains("/dim-1/");
                return end ? 1 : (nether ? -1 : 0);
        }

        /** Parses one entities/r.*.mca region file into dogehaxEntityChunks
         *  ("dim:cx,cz" -> flat modern entity list). Handles BOTH the real
         *  vanilla 1.17+ chunk shape ({DataVersion, Position IntArray,
         *  entities:[{DataVersion, entity:{...}}]}) and older flat DogeHax
         *  exports ({xPos, zPos, entities:[...]}). */
        private static void collectEntityRegion(String rawPath, byte[] b) {
                try {
                        int dogeDim = dogeDimOf(rawPath);
                        RegionFile mca = new RegionFile(new RandomAccessMemoryFile(b, b.length));
                        for(int j = 0; j < 32; ++j) {
                                for(int k = 0; k < 32; ++k) {
                                        if(!mca.isChunkSaved(j, k)) {
                                                continue;
                                        }
                                        try {
                                                NBTTagCompound ec = CompressedStreamTools.read(mca.getChunkDataInputStream(j, k));
                                                int ecx, ecz;
                                                if (ec.hasKey("Position", 11)) {
                                                        int[] parr = ec.getIntArray("Position");
                                                        if (parr == null || parr.length < 2) continue;
                                                        ecx = parr[0];
                                                        ecz = parr[1];
                                                } else {
                                                        ecx = ec.getInteger("xPos");
                                                        ecz = ec.getInteger("zPos");
                                                }
                                                NBTTagList el = ec.getTagList("entities", 10);
                                                NBTTagList flat = new NBTTagList();
                                                for (int ei = 0; ei < el.tagCount(); ei++) {
                                                        NBTTagCompound we = el.getCompoundTagAt(ei);
                                                        if (we.hasKey("entity", 10)) {
                                                                flat.appendTag(we.getCompoundTag("entity"));
                                                        } else if (we.hasKey("id")) {
                                                                flat.appendTag(we); // already flat
                                                        }
                                                }
                                                if (flat.tagCount() > 0) {
                                                        dogehaxEntityChunks.put(dogeDim + ":" + ecx + "," + ecz, flat);
                                                }
                                        }catch(Throwable t2) {
                                                logger.error("{}: Could not read entity chunk: {}, {}", rawPath, j, k);
                                                logger.error(t2);
                                        }
                                }
                        }
                }catch(Throwable t) {
                        logger.error("{}: Could not read entity region file", rawPath);
                        logger.error(t);
                }
        }

        public static void importWorld(byte[] archiveContents, String newName) throws IOException {
                if (archiveContents == null || archiveContents.length == 0 || newName == null || newName.trim().isEmpty()) {
                        throw new IOException("World archive and name must not be empty");
                }

                try {
                        importWorld0(archiveContents, newName);
                } finally {
                        // never keep entity NBT of a finished (or failed) import
                        // resident in the worker - clear it on EVERY exit path
                        dogehaxEntityChunks.clear();
                }
        }

        private static void importWorld0(byte[] archiveContents, String newName) throws IOException {
                // never carry leftovers of a previous (possibly aborted) import
                dogehaxEntityChunks.clear();

                logger.info("Importing world \"{}\" from MCA", newName);
                String folderName = newName.replace('\\', '_').replaceAll("[\\./\"]", "_");
                VFile2 worldDir = EaglerIntegratedServerWorker.anvilConverter.getSaveLoader(folderName, false).getWorldDirectory();
                while(WorldsDB.newVFile(worldDir, "level.dat").exists() || WorldsDB.newVFile(worldDir, "level.dat_old").exists()) {
                        folderName += "_";
                        worldDir = EaglerIntegratedServerWorker.anvilConverter.getSaveLoader(folderName, false).getWorldDirectory();
                }
                List<char[]> fileNames = new ArrayList<>();
                try(ZipInputStream zis = new ZipInputStream(new EaglerInputStream(archiveContents))) {
                        ZipEntry folderNameFile = null;
                        while((folderNameFile = zis.getNextEntry()) != null) {
                                if (folderNameFile.getName().contains("__MACOSX/")) continue;
                                if (folderNameFile.isDirectory()) continue;
                                String lowerName = folderNameFile.getName().toLowerCase();
                                if (!(lowerName.endsWith(".dat") || lowerName.endsWith(".dat_old") || lowerName.endsWith(".mca") || lowerName.endsWith(".mcr"))) continue;
                                validateFileName(folderNameFile.getName());
                                fileNames.add(folderNameFile.getName().toCharArray());
                        }
                }
                if (fileNames.isEmpty()) {
                        throw new IOException("World archive contains no world data files");
                }

                // DogeHax: PRE-SCAN the entities/r.*.mca files so the entity
                // data is ready no matter what order the zip lists entries in
                // (DogeHax exports write region files first - without this
                // pre-scan the chunks would merge before the entities were
                // collected and every entity would be lost)
                try(ZipInputStream zis = new ZipInputStream(new EaglerInputStream(archiveContents))) {
                        ZipEntry f = null;
                        while((f = zis.getNextEntry()) != null) {
                                if (f.getName().contains("__MACOSX/") || f.isDirectory()) continue;
                                String ln = f.getName().toLowerCase();
                                if (!ln.endsWith(".mca")) continue;
                                String fn = f.getName();
                                int slash = fn.lastIndexOf('/');
                                String tail = slash >= 0 ? fn.substring(slash + 1) : fn;
                                String dir = slash >= 0 ? fn.substring(0, slash + 1).toLowerCase() : "";
                                if (!tail.startsWith("r.") || !(dir.endsWith("entities/"))) continue;
                                byte[] b;
                                int sz = (int) f.getSize();
                                if (sz >= 0) {
                                        b = new byte[sz];
                                        int j = 0, k;
                                        while (j < b.length && (k = zis.read(b, j, b.length - j)) != -1) {
                                                j += k;
                                        }
                                } else {
                                        b = EaglerInputStream.inputStreamToBytesNoClose(zis);
                                }
                                collectEntityRegion(fn, b);
                        }
                }

                boolean convertMap = false;
                String firstFileName = new String(fileNames.get(0));
                int commonPrefixLength = firstFileName.length();
                for (char[] fileName : fileNames) {
                        int i = 0;
                        while (i < commonPrefixLength && i < fileName.length && firstFileName.charAt(i) == fileName[i]) {
                                ++i;
                        }
                        commonPrefixLength = i;
                }
                int folderPrefixOffset = firstFileName.lastIndexOf('/', commonPrefixLength - 1) + 1;
                
                WorldInfo info = null;
                boolean isWorld152 = false;
                boolean hasLevelData = false;
                try(ZipInputStream zis = new ZipInputStream(new EaglerInputStream(archiveContents))) {
                        ZipEntry f = null;
                        while((f = zis.getNextEntry()) != null) {
                                if (f.isDirectory() || f.getName().contains("__MACOSX/")) continue;
                                String lowerName = f.getName().toLowerCase();
                                if (!(lowerName.endsWith(".dat") || lowerName.endsWith(".dat_old") || lowerName.endsWith(".mca") || lowerName.endsWith(".mcr"))) continue;
                                byte[] b;
                                int sz = (int)f.getSize();
                                if(sz >= 0) {
                                        b = new byte[sz];
                                        int j = 0, k;
                                        while(j < b.length && (k = zis.read(b, j, b.length - j)) != -1) {
                                                j += k;
                                        }
                                }else {
                                        b = EaglerInputStream.inputStreamToBytesNoClose(zis);
                                }
                                String fileName = f.getName().substring(folderPrefixOffset);
                                if (fileName.equals("level.dat") || fileName.equals("level.dat_old")) {
                                        NBTTagCompound worldDatNBT = CompressedStreamTools.readCompressed(new EaglerInputStream(b));
                                        if (!worldDatNBT.hasKey("Data", 10)) {
                                                throw new IOException("Error reading 'Data' from " + fileName);
                                        }
                                        NBTTagCompound worldData = worldDatNBT.getCompoundTag("Data");
                                        if (fileName.equals("level.dat")) {
                                                hasLevelData = true;
                                        }
                                        // DogeHax: versions with the modern
                                        // palette sections but pre-1.18 layout
                                        // (1.13-1.17) are neither 1.12 chunks nor
                                        // 26.4 chunks - they would silently
                                        // import as an EMPTY world. Reject
                                        // loudly instead of faking success.
                                        int worldDV = worldData.hasKey("DataVersion", 3) ? worldData.getInteger("DataVersion") : 0;
                                        if (worldDV >= 1519 && worldDV < 2865) {
                                                throw new IOException("Worlds from Minecraft 1.13-1.17 are not supported - "
                                                                + "re-save the world in 1.12 or 26.4 (1.18+) first");
                                        }
                                        info = new WorldInfo(worldData);
                                        int vers = info.getSaveVersion();
                                        convertMap = vers != 19133; //TODO
                                        
                                        //TODO
                                        if(vers == 0) { //Assume 1.5.2 world 
                                                convertMap = false;
                                                isWorld152 = true;
                                        }
                                }
                        }
                }
                if (!hasLevelData || info == null) {
                        throw new IOException("World archive is missing valid level.dat");
                }
                
                try(ZipInputStream zis = new ZipInputStream(new EaglerInputStream(archiveContents))) {
                        ZipEntry f = null;
                        int lastProgUpdate = 0;
                        int prog = 0;
                        while ((f = zis.getNextEntry()) != null) {
                                if (f.getName().contains("__MACOSX/")) continue;
                                if (f.isDirectory()) continue;
                                String lowerName = f.getName().toLowerCase();
                                if (!(lowerName.endsWith(".dat") || lowerName.endsWith(".dat_old") || lowerName.endsWith(".mca") || lowerName.endsWith(".mcr") || lowerName.endsWith(".bmp") || lowerName.endsWith("/icon.png") || lowerName.equals("icon.png"))) continue;
                                if (f.getName().length() < folderPrefixOffset) {
                                        throw new IOException("Invalid world archive path: " + f.getName());
                                }
                                byte[] b;
                                int sz = (int)f.getSize();
                                if(sz >= 0) {
                                        b = new byte[sz];
                                        int j = 0, k;
                                        while(j < b.length && (k = zis.read(b, j, b.length - j)) != -1) {
                                                j += k;
                                        }
                                }else {
                                        b = EaglerInputStream.inputStreamToBytesNoClose(zis);
                                }
                                String fileName = f.getName().substring(folderPrefixOffset);
                                validateFileName(fileName);
                                if (fileName.equals("level.dat") || fileName.equals("level.dat_old")) {
                                        NBTTagCompound worldDatNBT = CompressedStreamTools.readCompressed(new EaglerInputStream(b));
        
                                        if (!worldDatNBT.hasKey("Data", 10)) {
                                                throw new IOException("World metadata is missing its Data compound");
                                        }
                                        NBTTagCompound worldData = worldDatNBT.getCompoundTag("Data");
                                        // DogeHax: a vanilla modern world (DataVersion >= 2865 = 1.18,
                                        // the same gate as the chunk sections format) goes
                                        // through the modern converter first: version stamps
                                        // 1.12-ified and player items translated to their
                                        // dogehax/1.12 counterparts (importItem handles both
                                        // the 1.13-1.20.4 and the 1.20.5+ item shapes)
                                        try {
                                                int dogehaxDV = worldData.hasKey("DataVersion", 3) ? worldData.getInteger("DataVersion") : 0;
                                                if (dogehaxDV >= 2865) {
                                                        worldDatNBT = dev.dogehax.worldsave.Vanilla264Save.importLevelDat(worldDatNBT);
                                                        worldData = worldDatNBT.getCompoundTag("Data");
                                                }
                                        } catch (Throwable t) {
                                                logger.error("26.4 level.dat import failed, continuing with raw tags", t);
                                        }
                                        NBTTagCompound gameRulesNBT = worldData.getCompoundTag("GameRules");
                                        worldData.setTag("GameRules", gameRulesNBT);
                                        worldData.setString("LevelName", newName);
                                        worldData.setLong("LastPlayed", System.currentTimeMillis());
                                        worldData.setInteger("version", 19133);
                                        NBTTagCompound version = new NBTTagCompound();
                                        version.setString("Name", "1.12.2");
                                        worldData.setTag("Version", version);
                                        if(isWorld152) { //1.5.2 worlds should only be imported here
                                                WorldInfo.initEaglerVersion(worldData);
                                        }
                                        EaglerOutputStream bo = new EaglerOutputStream();
                                        CompressedStreamTools.writeCompressed(worldDatNBT, bo);
                                        b = bo.toByteArray();
                                        VFile2 ff = WorldsDB.newVFile(worldDir, fileName);
                                        ff.setAllBytes(b);
                                        prog += b.length;
                                } else if ((fileName.endsWith(".mcr") || fileName.endsWith(".mca")) && (fileName.startsWith("entities/") || fileName.startsWith("DIM1/entities/") || fileName.startsWith("DIM-1/entities/"))) {
                                        // entity region files were collected by the PRE-SCAN
                                        // at the top of importWorld (order-independent);
                                        // nothing to do here
                                } else if ((fileName.endsWith(".mcr") || fileName.endsWith(".mca")) && (fileName.startsWith("region/") || fileName.startsWith("DIM1/region/") || fileName.startsWith("DIM-1/region/"))) {
                                        VFile2 chunkFolder = WorldsDB.newVFile(worldDir, fileName.startsWith("DIM1") ? "level1" : (fileName.startsWith("DIM-1") ? "level-1" : "level0"));
                                        String chunkFolderName = chunkFolder.getName();
                                        BiomeProvider biomeprovider = null;
                                        
                                        if(chunkFolderName.contains("level1")) {
                                                biomeprovider = new BiomeProviderSingle(Biomes.SKY);
                                        } else if(chunkFolderName.contains("level-1")) {
                                                biomeprovider = new BiomeProviderSingle(Biomes.HELL);
                                        }
                                        
                                        if(biomeprovider == null) {
                                                if(info != null && info.getTerrainType() == WorldType.FLAT) {
                                                        biomeprovider = new BiomeProviderSingle(Biomes.PLAINS);
                                                } else {
                                                        biomeprovider = new BiomeProvider(info);
                                                }
                                        }
                                        
                                        RegionFile mca = new RegionFile(new RandomAccessMemoryFile(b, b.length));
                                        int loadChunksCount = 0;
                                        for(int j = 0; j < 32; ++j) {
                                                for(int k = 0; k < 32; ++k) {
                                                        if(!convertMap) {
                                                                if(mca.isChunkSaved(j, k)) {
                                                                        NBTTagCompound chunkNBT;
                                                                        NBTTagCompound chunkLevel;
                                                                        try {
                                                                                chunkNBT = CompressedStreamTools.read(mca.getChunkDataInputStream(j, k));
                                                                                // DogeHax: a modern (26.4) chunk carries "sections"
                                                                                // instead of the 1.12 "Level" - run it through the
                                                                                // modern converter: block palettes decoded to 1.12
                                                                                // states, below-zero sections into the dogehax
                                                                                // below-zero store tag, items/entities translated.
                                                                                // External entities (entities/r.*.mca) merge in
                                                                                // first so they take the same conversion path.
                                                                                if(chunkNBT.hasKey("sections", 9) && !chunkNBT.hasKey("Level", 10)) {
                                                                                        try {
                                                                                                String ekey = dogeDimOf(fileName) + ":" + chunkNBT.getInteger("xPos") + "," + chunkNBT.getInteger("zPos");
                                                                                                NBTTagList ext = dogehaxEntityChunks.remove(ekey);
                                                                                                if (ext != null) {
                                                                                                        // external entities REPLACE the in-chunk
                                                                                                        // list (vanilla >=1.17 semantics) - appending
                                                                                                        // would duplicate them on round trips
                                                                                                        chunkNBT.setTag("entities", ext);
                                                                                                }
                                                                                        } catch (Throwable dogeEIgn) {
                                                                                        }
                                                                                        chunkNBT = dev.dogehax.worldsave.Vanilla264Save.importChunk(chunkNBT);
                                                                                }
                                                                                if(!chunkNBT.hasKey("Level", 10)) {
                                                                                        throw new IOException("Chunk is missing level data!");
                                                                                }
                                                                                chunkLevel = chunkNBT.getCompoundTag("Level");
                                                                        }catch(Throwable t) {
                                                                                logger.error("{}: Could not read chunk: {}, {}", fileName, j, k);
                                                                                logger.error(t);
                                                                                continue;
                                                                        }
                                                                        int chunkX = chunkLevel.getInteger("xPos");
                                                                        int chunkZ = chunkLevel.getInteger("zPos");
                                                                        VFile2 chunkOut = WorldsDB.newVFile(chunkFolder, EaglerChunkLoader.getChunkPath(chunkX, chunkZ) + ".dat");
                                                                        if(chunkOut.exists()) {
                                                                                logger.error("{}: Chunk already exists: {}", fileName, chunkOut.getPath());
                                                                                continue;
                                                                        }
                                                                        EaglerOutputStream bao = new EaglerOutputStream();
                                                                        CompressedStreamTools.writeCompressed(chunkNBT, bao);
                                                                        b = bao.toByteArray();
                                                                        chunkOut.setAllBytes(b);
                                                                        prog += b.length;
                                                                        if (prog - lastProgUpdate > 25000) {
                                                                                lastProgUpdate = prog;
                                                                                EaglerIntegratedServerWorker.sendProgress("singleplayer.busy.importing.2", prog);
                                                                        }
                                                                        ++loadChunksCount;
                                                                }
                                                        } else {
                                                                if(mca.isChunkSaved(j, k)) {
                                                                        NBTTagCompound nbttagcompound;
                                                                        NBTTagCompound chunkLevel;
                                                                        DataInputStream datainputstream = null;
                                                                        try {
                                                                                datainputstream = mca.getChunkDataInputStream(j, k);
                                                                        
                                                                                if (datainputstream == null) {
                                                                                        logger.warn("Failed to fetch input stream");
                                                                                        continue;
                                                                                }
                                                                        
                                                                                nbttagcompound = CompressedStreamTools.read(datainputstream);
                                                                                datainputstream.close();
                                                                                if(!nbttagcompound.hasKey("Level", 10)) {
                                                                                        throw new IOException("Chunk is missing level data!");
                                                                                }
                                                                                chunkLevel = nbttagcompound.getCompoundTag("Level");
                                                                        }catch(Throwable t) {
                                                                                if(datainputstream != null) {
                                                                                        datainputstream.close();
                                                                                }
                                                                                logger.error("{}: Could not read chunk: {}, {}", fileName, j, k);
                                                                                logger.error(t);
                                                                                continue;
                                                                        }
                                                                        
                                                                        ChunkLoader.AnvilConverterData chunkloader$anvilconverterdata = ChunkLoader.load(chunkLevel);
                                                                        NBTTagCompound nbttagcompound2 = new NBTTagCompound();
                                                                        NBTTagCompound nbttagcompound3 = new NBTTagCompound();
                                                                        nbttagcompound2.setTag("Level", nbttagcompound3);
                                                                        
                                                                        ChunkLoader.convertToAnvilFormat(chunkloader$anvilconverterdata, nbttagcompound3, biomeprovider);
                                                                        
                                                                        int chunkX = chunkLevel.getInteger("xPos");
                                                                        int chunkZ = chunkLevel.getInteger("zPos");
                                                                        VFile2 chunkOut = WorldsDB.newVFile(chunkFolder, EaglerChunkLoader.getChunkPath(chunkX, chunkZ) + ".dat");
                                                                        if(chunkOut.exists()) {
                                                                                logger.error("{}: Chunk already exists: {}", fileName, chunkOut.getPath());
                                                                                continue;
                                                                        }
                                                                        
                                                                        EaglerOutputStream bao = new EaglerOutputStream();
                                                                        CompressedStreamTools.writeCompressed(nbttagcompound2, bao);
                                                                        b = bao.toByteArray();
                                                                        chunkOut.setAllBytes(b);
                                                                        prog += b.length;
                                                                        if (prog - lastProgUpdate > 25000) {
                                                                                lastProgUpdate = prog;
                                                                                EaglerIntegratedServerWorker.sendProgress("singleplayer.busy.importing.2", prog);
                                                                        }
                                                                        ++loadChunksCount;
                                                                }
                                                        }
                                                }
                                        }
                                        logger.info("{}: Imported {} chunks successfully ({} bytes)", fileName, loadChunksCount, prog);
                                } else if (fileName.startsWith("playerdata/") || fileName.startsWith("stats/")) {
                                        //TODO: LAN player inventories
                                } else if (fileName.equals("icon.png") || fileName.startsWith("data/") || fileName.startsWith("players/") || fileName.startsWith("eagler/skulls/")) {
                                        VFile2 ff = WorldsDB.newVFile(worldDir, fileName);
                                        ff.setAllBytes(b);
                                        prog += b.length;
                                } else if (!fileName.equals("level.dat_mcr") && !fileName.equals("session.lock")) {
                                        logger.info("Skipping file: {}", fileName);
                                }
                                if (prog - lastProgUpdate > 25000) {
                                        lastProgUpdate = prog;
                                        EaglerIntegratedServerWorker.sendProgress("singleplayer.busy.importing.2", prog);
                                }
                        }
                }
                
                //workaround for another 1.5.2 bug
                VFile2 file = new VFile2(worldDir, "level.dat_old");
                if(!file.exists()) {
                        VFile2 file2 = new VFile2(worldDir, "level.dat");
                        file.setAllBytes(file2.getAllBytes());
                }
                
                logger.info("MCA was successfully extracted into directory \"{}\"", worldDir.getPath());
                String[] worldsTxt = FileUtils.worldsList.getAllLines();
                if(worldsTxt == null || worldsTxt.length <= 0 || (worldsTxt.length == 1 && worldsTxt[0].trim().length() <= 0)) {
                        worldsTxt = new String[] { folderName };
                }else {
                        String[] tmp = worldsTxt;
                        worldsTxt = new String[worldsTxt.length + 1];
                        System.arraycopy(tmp, 0, worldsTxt, 0, tmp.length);
                        worldsTxt[worldsTxt.length - 1] = folderName;
                }
                FileUtils.worldsList.setAllChars(String.join("\n", worldsTxt));
        }

        private static void validateFileName(String fileName) throws IOException {
                if (fileName == null || fileName.isEmpty() || fileName.startsWith("/") || fileName.indexOf('\\') >= 0) {
                        throw new IOException("Invalid world archive path: " + fileName);
                }

                for (String part : fileName.split("/")) {
                        if (part.isEmpty() || ".".equals(part) || "..".equals(part)) {
                                throw new IOException("Invalid world archive path: " + fileName);
                        }
                }
        }

        public static byte[] exportWorld(String folderName) throws IOException {
                EaglerOutputStream bao = new EaglerOutputStream();
                VFile2 worldFolder;
                try(ZipOutputStream zos = new ZipOutputStream(bao)) {
                        zos.setComment("contains backup of world '" + folderName + "'");
                        worldFolder = EaglerIntegratedServerWorker.anvilConverter.getSaveLoader(folderName, false).getWorldDirectory();
                        logger.info("Exporting world directory \"{}\" as MCA", worldFolder.getPath());
                        VFile2 vf = WorldsDB.newVFile(worldFolder, "level.dat");
                        byte[] b;
                        int lastProgUpdate = 0;
                        int prog = 0;
                        boolean safe = false;
                        if(vf.exists()) {
                                zos.putNextEntry(new ZipEntry(folderName + "/level.dat"));
                                b = vf.getAllBytes();
                                // DogeHax: stamp the level.dat as vanilla 26.4 (DataVersion 5136,
                                // modern Version block, WorldGenSettings, modern player items)
                                try {
                                        NBTTagCompound levelDat = CompressedStreamTools.readCompressed(new EaglerInputStream(b));
                                        b = dev.dogehax.worldsave.Vanilla264Save.exportLevelDat(levelDat);
                                        // DogeHax: the below-zero export regenerates missing chunks on
                                        // demand, but no world is loaded on the title-screen export
                                        // path - feed the generator the world's real seed so the
                                        // exported deepslate matches the in-game terrain
                                        try {
                                                long wseed = levelDat.getCompoundTag("Data").getLong("RandomSeed");
                                                dev.dogehax.tuffx.BelowZeroGen.setExportSeed(wseed);
                                        } catch (Throwable ignored) {
                                        }
                                }catch(Throwable t) {
                                        logger.error("level.dat 26.4 stamp failed, writing as-is", t);
                                }
                                zos.write(b);
                                prog += b.length;
                                safe = true;
                        }
                        vf = WorldsDB.newVFile(worldFolder, "level.dat_old");
                        if(vf.exists()) {
                                zos.putNextEntry(new ZipEntry(folderName + "/level.dat_old"));
                                b = vf.getAllBytes();
                                zos.write(b);
                                prog += b.length;
                                safe = true;
                        }
                        if (prog - lastProgUpdate > 25000) {
                                lastProgUpdate = prog;
                                EaglerIntegratedServerWorker.sendProgress("singleplayer.busy.exporting.2", prog);
                        }
                        String[] srcFolderNames = new String[] { "level0", "level-1", "level1" };
                        String[] dstFolderNames = new String[] { "/region/", "/DIM-1/region/", "/DIM1/region/" };
                        List<VFile2> fileList;
                        for(int i = 0; i < 3; ++i) {
                                vf = WorldsDB.newVFile(worldFolder, srcFolderNames[i]);
                                fileList = vf.listFiles(true);
                                String regionFolder = folderName + dstFolderNames[i];
                                logger.info("Converting chunks in \"{}\" as MCA to \"{}\"...", vf.getPath(), regionFolder);
                                Map<String,RegionFile> regionFiles = new HashMap<>();
                                // DogeHax: 26.4 loads entities ONLY from entities/r.*.mca
                                // (since 1.17 the entities tag inside region chunks is
                                // ignored) - carry the chunk's entities there too
                                Map<String,RegionFile> entityRegionFiles = new HashMap<>();
                                String[] entityFolderNames = { folderName + "/entities/",
                                                folderName + "/DIM-1/entities/", folderName + "/DIM1/entities/" };
                                for(int k = 0, l = fileList.size(); k < l; ++k) {
                                        VFile2 chunkFile = fileList.get(k);
                                        NBTTagCompound chunkNBT;
                                        NBTTagCompound chunkLevel;
                                        try {
                                                b = chunkFile.getAllBytes();
                                                chunkNBT = CompressedStreamTools.readCompressed(new EaglerInputStream(b));
                                                if(!chunkNBT.hasKey("Level", 10)) {
                                                        throw new IOException("Chunk is missing level data!");
                                                }
                                                chunkLevel = chunkNBT.getCompoundTag("Level");
                                        }catch(IOException t) {
                                                logger.error("Could not read chunk: {}", chunkFile.getPath());
                                                logger.error(t);
                                                continue;
                                        }
                                        int chunkX = chunkLevel.getInteger("xPos");
                                        int chunkZ = chunkLevel.getInteger("zPos");
                                        // DogeHax: convert the chunk into the vanilla 26.4
                                        // sections/palette format (modern block_states, renamed
                                        // block entities/entities, modernized items, and the
                                        // below-zero singleplayer layer as real deepslate
                                        // sections down to y=-64). Only the overworld (i == 0)
                                        // carries a below-zero layer; its STORED form (saved
                                        // player edits from earlier sessions) wins over a fresh
                                        // regeneration.
                                        try {
                                                short[][] belowZero = null;
                                                if (i == 0) {
                                                        belowZero = dev.dogehax.tuffx.BelowZeroGen.decodeStoredNbt(
                                                                        chunkLevel.getCompoundTag("dogehax:below_zero"));
                                                        if (belowZero == null) {
                                                                belowZero = dev.dogehax.tuffx.BelowZeroGen.exportChunk(chunkX, chunkZ);
                                                        }
                                                }
                                                chunkNBT = dev.dogehax.worldsave.Vanilla264Save.exportChunk(chunkNBT, belowZero);
                                        }catch(Throwable t) {
                                                // a failed conversion must NOT fall back to the
                                                // raw 1.12 tags: a 1.12-format chunk inside a
                                                // 26.4-stamped zip is a hybrid vanilla can never
                                                // load. Skip the chunk entirely instead.
                                                logger.error("26.4 conversion failed for chunk {}, {} - skipping chunk", chunkX, chunkZ);
                                                logger.error(t);
                                                continue;
                                        }
                                        // DogeHax: 26.4 loads entities ONLY from the
                                        // entities/r.*.mca region files (since 1.17 the
                                        // in-chunk tag is ignored) - move them there in the
                                        // REAL vanilla entity-chunk shape:
                                        // {DataVersion, Position:[cx,cz], entities:[{DataVersion, entity:{...}}]}
                                        try {
                                                NBTTagList dogeEnts = chunkNBT.getTagList("entities", 10);
                                                if (dogeEnts.tagCount() > 0 && chunkNBT.hasKey("DataVersion", 3)) {
                                                        NBTTagList wrapped = new NBTTagList();
                                                        for (int ei = 0; ei < dogeEnts.tagCount(); ei++) {
                                                                NBTTagCompound we = new NBTTagCompound();
                                                                we.setInteger("DataVersion", chunkNBT.getInteger("DataVersion"));
                                                                we.setTag("entity", dogeEnts.getCompoundTagAt(ei));
                                                                wrapped.appendTag(we);
                                                        }
                                                        NBTTagCompound entChunk = new NBTTagCompound();
                                                        entChunk.setInteger("DataVersion", chunkNBT.getInteger("DataVersion"));
                                                        entChunk.setIntArray("Position", new int[] { chunkX, chunkZ });
                                                        entChunk.setTag("entities", wrapped);
                                                        String efn = "r." + (chunkX >> 5) + "." + (chunkZ >> 5) + ".mca";
                                                        RegionFile erf = entityRegionFiles.get(efn);
                                                        if (erf == null) {
                                                                erf = new RegionFile(new RandomAccessMemoryFile(new byte[65536], 0));
                                                                entityRegionFiles.put(efn, erf);
                                                        }
                                                        try (DataOutputStream edos = erf.getChunkDataOutputStream(chunkX & 31, chunkZ & 31)) {
                                                                CompressedStreamTools.write(entChunk, edos);
                                                        }
                                                }
                                                // vanilla >=1.17 never reads the in-chunk tag -
                                                // remove it so a DogeHax export -> import round
                                                // trip cannot duplicate the entities
                                                chunkNBT.removeTag("entities");
                                        }catch(Throwable t) {
                                                logger.error("entities export failed for chunk {}, {}", chunkX, chunkZ);
                                                logger.error(t);
                                        }
                                        String regionFileName = "r." + (chunkX >> 5) + "." + (chunkZ >> 5) + ".mca";
                                        RegionFile rf = regionFiles.get(regionFileName);
                                        if(rf == null) {
                                                rf = new RegionFile(new RandomAccessMemoryFile(new byte[65536], 0));
                                                regionFiles.put(regionFileName, rf);
                                        }
                                        try(DataOutputStream dos = rf.getChunkDataOutputStream(chunkX & 31, chunkZ & 31)) {
                                                CompressedStreamTools.write(chunkNBT, dos);
                                        }catch(IOException t) {
                                                logger.error("Could not write chunk to {}: {}", regionFileName, chunkFile.getPath());
                                                logger.error(t);
                                                continue;
                                        }
                                        prog += b.length;
                                        if (prog - lastProgUpdate > 25000) {
                                                lastProgUpdate = prog;
                                                EaglerIntegratedServerWorker.sendProgress("singleplayer.busy.exporting.2", prog);
                                        }
                                }
                                if(regionFiles.isEmpty()) {
                                        logger.info("No region files were generated");
                                }
                                for(Entry<String,RegionFile> etr : regionFiles.entrySet()) {
                                        String regionPath = regionFolder + etr.getKey();
                                        logger.info("Writing region file: {}", regionPath);
                                        zos.putNextEntry(new ZipEntry(regionPath));
                                        zos.write(etr.getValue().getFile().getByteArray());
                                }
                                if(!entityRegionFiles.isEmpty()) {
                                        for(Entry<String,RegionFile> etr : entityRegionFiles.entrySet()) {
                                                String entPath = entityFolderNames[i] + etr.getKey();
                                                logger.info("Writing entity region file: {}", entPath);
                                                zos.putNextEntry(new ZipEntry(entPath));
                                                zos.write(etr.getValue().getFile().getByteArray());
                                        }
                                }
                        }
                        logger.info("Copying extra world data...");
                        fileList = WorldsDB.newVFile(worldFolder, "data").listFiles(false);
                        for(int k = 0, l = fileList.size(); k < l; ++k) {
                                VFile2 dataFile = fileList.get(k);
                                zos.putNextEntry(new ZipEntry(folderName + "/data/" + dataFile.getName()));
                                b = dataFile.getAllBytes();
                                zos.write(b);
                                prog += b.length;
                                if (prog - lastProgUpdate > 25000) {
                                        lastProgUpdate = prog;
                                        EaglerIntegratedServerWorker.sendProgress("singleplayer.busy.exporting.2", prog);
                                }
                        }
                        // 1.12 stores player files in "playerdata"; "players" is the older Eaglercraft name
                        String[] playerFolders = new String[] { "playerdata", "players" };
                        for(int pf = 0; pf < playerFolders.length; ++pf) {
                                fileList = WorldsDB.newVFile(worldFolder, playerFolders[pf]).listFiles(false);
                                for(int k = 0, l = fileList.size(); k < l; ++k) {
                                        VFile2 dataFile = fileList.get(k);
                                        zos.putNextEntry(new ZipEntry(folderName + "/" + playerFolders[pf] + "/" + dataFile.getName()));
                                        b = dataFile.getAllBytes();
                                        zos.write(b);
                                        prog += b.length;
                                        if (prog - lastProgUpdate > 25000) {
                                                lastProgUpdate = prog;
                                                EaglerIntegratedServerWorker.sendProgress("singleplayer.busy.exporting.2", prog);
                                        }
                                }
                        }
                        vf = WorldsDB.newVFile(worldFolder, "icon.png");
                        if(vf.exists()) {
                                zos.putNextEntry(new ZipEntry(folderName + "/icon.png"));
                                zos.write(vf.getAllBytes());
                        }
                        fileList = WorldsDB.newVFile(worldFolder, "eagler/skulls").listFiles(false);
                        for(int k = 0, l = fileList.size(); k < l; ++k) {
                                VFile2 dataFile = fileList.get(k);
                                zos.putNextEntry(new ZipEntry(folderName + "/eagler/skulls/" + dataFile.getName()));
                                b = dataFile.getAllBytes();
                                zos.write(b);
                                prog += b.length;
                                if (prog - lastProgUpdate > 25000) {
                                        lastProgUpdate = prog;
                                        EaglerIntegratedServerWorker.sendProgress("singleplayer.busy.exporting.2", prog);
                                }
                        }
                }
                logger.info("World directory \"{}\" was successfully exported as MCA", worldFolder.getPath());
                return bao.toByteArray();
        }

}