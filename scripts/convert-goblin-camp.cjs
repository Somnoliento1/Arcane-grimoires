const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

// Litematica stores a gzipped, big-endian NBT compound. Keep the original tag
// types so block-entity data and palette properties are copied losslessly.
const tag = (type, value) => ({ type, value });
const integer = value => tag(3, value);
const string = value => tag(8, value);
const compound = value => tag(10, value);
const list = (type, values) => tag(9, { type, values });

function readNbt(bytes) {
    let offset = 0;
    const read = (method, length) => { const value = bytes[method](offset); offset += length; return value; };
    const u8 = () => read('readUInt8', 1);
    const i32 = () => read('readInt32BE', 4);
    const text = () => { const size = read('readUInt16BE', 2); const value = bytes.toString('utf8', offset, offset + size); offset += size; return value; };
    function payload(type) {
        switch (type) {
            case 1: return read('readInt8', 1);
            case 2: return read('readInt16BE', 2);
            case 3: return i32();
            case 4: return read('readBigInt64BE', 8);
            case 5: return read('readFloatBE', 4);
            case 6: return read('readDoubleBE', 8);
            case 7: return Array.from({ length: i32() }, () => read('readInt8', 1));
            case 8: return text();
            case 9: { const child = u8(), size = i32(); return { type: child, values: Array.from({ length: size }, () => payload(child)) }; }
            case 10: { const result = {}; let child; while ((child = u8()) !== 0) result[text()] = tag(child, payload(child)); return result; }
            case 11: return Array.from({ length: i32() }, i32);
            case 12: return Array.from({ length: i32() }, () => read('readBigInt64BE', 8));
            default: throw new Error(`Unsupported NBT tag ${type}`);
        }
    }
    if (u8() !== 10) throw new Error('Expected a compound root');
    text();
    return payload(10);
}

function writeNbt(root) {
    const chunks = [];
    const write = (method, length, value) => { const bytes = Buffer.alloc(length); bytes[method](value); chunks.push(bytes); };
    const u8 = value => write('writeUInt8', 1, value);
    const i32 = value => write('writeInt32BE', 4, value);
    const text = value => { const bytes = Buffer.from(value, 'utf8'); write('writeUInt16BE', 2, bytes.length); chunks.push(bytes); };
    function payload(type, value) {
        switch (type) {
            case 1: write('writeInt8', 1, value); break;
            case 2: write('writeInt16BE', 2, value); break;
            case 3: i32(value); break;
            case 4: write('writeBigInt64BE', 8, value); break;
            case 5: write('writeFloatBE', 4, value); break;
            case 6: write('writeDoubleBE', 8, value); break;
            case 7: i32(value.length); for (const entry of value) write('writeInt8', 1, entry); break;
            case 8: text(value); break;
            case 9: u8(value.type); i32(value.values.length); for (const entry of value.values) payload(value.type, entry); break;
            case 10: for (const [name, entry] of Object.entries(value)) { u8(entry.type); text(name); payload(entry.type, entry.value); } u8(0); break;
            case 11: i32(value.length); for (const entry of value) i32(entry); break;
            case 12: i32(value.length); for (const entry of value) write('writeBigInt64BE', 8, entry); break;
            default: throw new Error(`Unsupported NBT tag ${type}`);
        }
    }
    u8(10); text(''); payload(10, root);
    return zlib.gzipSync(Buffer.concat(chunks));
}

const NAMES = ['caldero', 'choza', 'choza2', 'choza3', 'choza4', 'torre', 'totem'];
const value = (obj, name) => obj[name]?.value;
const coords = obj => ['x', 'y', 'z'].map(axis => value(obj, axis));
const input = process.argv[2];
if (!input) throw new Error('Pass the folder containing the seven .litematic files');
const originals = new Map(NAMES.map(name => [name, readNbt(zlib.gunzipSync(fs.readFileSync(path.join(input, `${name}.litematic`))))]));

function unpackRegion(fields) {
    const size = coords(value(fields, 'Size')).map(Math.abs);
    const palette = value(fields, 'BlockStatePalette').values;
    const bits = Math.max(2, Math.ceil(Math.log2(palette.length)));
    const words = value(fields, 'BlockStates');
    const mask = (1n << BigInt(bits)) - 1n;
    const [width, height, depth] = size;
    const blocks = [];
    for (let y = 0; y < height; y++) for (let z = 0; z < depth; z++) for (let x = 0; x < width; x++) {
        const index = (y * depth * width + z * width + x) * bits;
        const word = index >>> 6, shift = BigInt(index & 63);
        let raw = BigInt.asUintN(64, words[word]) >> shift;
        if (Number(shift) + bits > 64) raw |= BigInt.asUintN(64, words[word + 1]) << (64n - shift);
        const state = palette[Number(raw & mask)];
        if (!state) throw new Error('Invalid palette index');
        blocks.push({ x, y, z, state });
    }
    return { size, blocks, blockEntities: value(fields, 'TileEntities')?.values || [] };
}

if (process.argv.includes('--inspect')) {
    for (const [name, data] of originals) {
        console.log(name, 'DataVersion', value(data, 'MinecraftDataVersion'), 'version', value(data, 'Version'));
        for (const [regionName, region] of Object.entries(value(data, 'Regions'))) {
            const fields = region.value;
            console.log(regionName, 'size', coords(value(fields, 'Size')), 'origin', coords(value(fields, 'Position')),
                'palette', value(fields, 'BlockStatePalette').values.map(state => value(state, 'Name')),
                'entities', value(fields, 'Entities')?.values.length, 'block entities', value(fields, 'TileEntities')?.values.map(be => value(be, 'id')));
            const {size, blocks, blockEntities} = unpackRegion(fields);
            for (const be of blockEntities) {
                const point = coords(be), at = blocks.find(block => [block.x,block.y,block.z].every((v,i)=>v===point[i]));
                console.log('  BE', point, value(be,'id'), at && value(at.state,'Name'), 'fields', Object.keys(be));
            }
            for(let y=0;y<size[1];y++) {
                console.log('  y=',y);
                for(let z=0;z<size[2];z++) console.log(blocks.filter(b=>b.y===y&&b.z===z).map(b=>{
                    const n=value(b.state,'Name').slice(10); return n==='air'?' ':n==='grass_block'||n==='dirt'?'.':n.includes('wool')?'W':n.includes('barrel')?'B':n.includes('campfire')?'F':n.includes('stairs')?'S':n.includes('trapdoor')?'T':n.includes('fence')?'|':n.includes('bed')?'b':n.includes('lantern')?'L':'*';
                }).join(''));
            }
        }
    }
    process.exit(0);
}

const resourceRoot = path.resolve(__dirname, '../src/main/resources/data/arcane_grimoires');
const templateRoot = path.join(resourceRoot, 'structure', 'goblin_camp');
const poolRoot = path.join(resourceRoot, 'worldgen', 'template_pool', 'goblin_camp');
const AIR = blockState('air');
const FLOOR = blockState('coarse_dirt');
const LOOT_ID = 'arcane_grimoires:chests/goblin_camp';

function blockState(name, properties = {}) {
    const state = { Name: string(`minecraft:${name}`) };
    if (Object.keys(properties).length) state.Properties = compound(Object.fromEntries(Object.entries(properties).map(([key,v])=>[key,string(v)])));
    return state;
}

const key = (x,y,z) => `${x},${y},${z}`;
const markerColumns = { caldero:[6,0], choza:[8,0], choza2:[6,0], choza3:[8,10], choza4:[0,8], totem:[0,3] };

function noise(x,z,salt) {
    let n=Math.imul(x+salt,0x5bd1e995)^Math.imul(z-salt,0x27d4eb2d);
    n=Math.imul(n^(n>>>15),0x85ebca6b);
    return (n^(n>>>13))>>>0;
}

class Template {
    constructor(name, width, height, depth) {
        this.name = name;
        this.size = [width,height,depth];
        this.blocks = new Map();
        this.entities = [];
    }
    set(x,y,z,state,nbt) {
        if ([x,y,z].some((n,i)=>n<0||n>=this.size[i])) throw new Error(`Out of bounds in ${this.name}: ${x},${y},${z}`);
        this.blocks.set(key(x,y,z), {x,y,z,state,nbt});
    }
    path(x,z) {
        if (x<0||z<0||x>=this.size[0]||z>=this.size[2]) return;
        const patch = noise(x>>1,z>>1,17)%10;
        const fine = noise(x,z,43)%10;
        this.set(x,0,z,blockState(patch<2&&fine<8?'gravel':patch<6?'coarse_dirt':'dirt_path'));
        for (let y=1;y<4;y++) {
            const existing = this.blocks.get(key(x,y,z));
            if (!existing || value(existing.state,'Name')==='minecraft:air') this.set(x,y,z,AIR);
        }
    }
    detail(x,z,name,properties={},nbt) {
        this.set(x,0,z,FLOOR);
        this.set(x,1,z,blockState(name,properties),nbt);
        for(let y=2;y<4;y++) this.set(x,y,z,AIR);
    }
    marker(x,z) {
        this.entities.push({ pos:list(6,[x+.5,1,z+.5]), blockPos:list(3,[x,1,z]), nbt:compound({
            id:string('minecraft:marker'), Tags:list(8,['arcane_grimoires.goblin_spawn','arcane_grimoires.goblin_camp',`arcane_grimoires.goblin_camp.${this.name}`])
        }) });
    }
    connector(x,z,direction,name,pool,target) {
        this.set(x,1,z,blockState('jigsaw',{orientation:`${direction}_up`}),{
            id:string('minecraft:jigsaw'), name:string(name), pool:string(pool), target:string(target),
            joint:string('aligned'), final_state:string('minecraft:air'), selection_priority:integer(0), placement_priority:integer(0)
        });
    }
    write() {
        // Finish each plot as a level clearing. The structure is placed after
        // vegetation so wild trees cannot grow through the tents and paths.
        // Keep the supplied architecture, details and explicit air untouched.
        const [width,height,depth] = this.size;
        for(let z=0;z<depth;z++) for(let x=0;x<width;x++) {
            if(!this.blocks.has(key(x,0,z))) {
                const grass=noise(x>>1,z>>1,67)%10!==0 || noise(x,z,71)%4===0;
                this.set(x,0,z,grass?blockState('grass_block',{snowy:'false'}):FLOOR);
            }
            for(let y=1;y<height;y++) if(!this.blocks.has(key(x,y,z))) this.set(x,y,z,AIR);
        }
        const palette=[], indexes=new Map();
        const blocks=[...this.blocks.values()].sort((a,b)=>a.y-b.y||a.z-b.z||a.x-b.x).map(block=>{
            const hash=JSON.stringify(block.state);
            if(!indexes.has(hash)) { indexes.set(hash,palette.length); palette.push(block.state); }
            const data={pos:list(3,[block.x,block.y,block.z]),state:integer(indexes.get(hash))};
            if(block.nbt) data.nbt=compound(block.nbt);
            return data;
        });
        fs.mkdirSync(templateRoot,{recursive:true});
        fs.writeFileSync(path.join(templateRoot,`${this.name}.nbt`),writeNbt({DataVersion:integer(3955),size:list(3,this.size),
            palette:list(10,palette), blocks:list(10,blocks), entities:list(10,this.entities)}));
        console.log(`${this.name}: ${this.size.join('×')}, ${blocks.length} blocks, ${this.entities.length} markers`);
    }
}

function copyOriginal(template, name, dx, dz) {
    const original = originals.get(name);
    if (value(original,'MinecraftDataVersion')!==3955) throw new Error(`Unexpected Minecraft version in ${name}`);
    const regions=Object.values(value(original,'Regions'));
    if(regions.length!==1) throw new Error(`Expected one region in ${name}`);
    const {blocks,blockEntities}=unpackRegion(regions[0].value);
    const entities=new Map(blockEntities.map(be=>[key(...coords(be)),be]));
    for(const block of blocks) {
        let state=structuredClone(block.state);
        let nbt=entities.get(key(block.x,block.y,block.z));
        const id=value(state,'Name');
        // These isolated full-height wool columns mark the exported selection corners.
        const guide=markerColumns[name];
        if(guide&&block.y>0&&block.x===guide[0]&&block.z===guide[1]&&id==='minecraft:green_wool') state=AIR;
        if(id==='minecraft:campfire'||id==='minecraft:soul_campfire'||id==='minecraft:candle') {
            if(state.Properties) state.Properties.value.lit=string('true');
        }
        if(nbt) {
            nbt=structuredClone(nbt);
            for(const axis of ['x','y','z']) delete nbt[axis];
        }
        if(id==='minecraft:chest'||id==='minecraft:barrel'||id==='minecraft:trapped_chest') {
            nbt={...nbt,id:string(id==='minecraft:trapped_chest'?'minecraft:chest':id),LootTable:string(LOOT_ID)};
            delete nbt.Items;
            delete nbt.LootTableSeed;
        }
        template.set(block.x+dx,block.y,block.z+dz,state,nbt);
    }
}

const barrel = () => ({id:string('minecraft:barrel'), LootTable:string(LOOT_ID)});
const chest = () => ({id:string('minecraft:chest'), LootTable:string(LOOT_ID)});
const prefix = 'arcane_grimoires:goblin_camp/';
const connectors = [
    {name:'choza',x:6,z:0,dir:'north'}, {name:'choza2',x:18,z:0,dir:'north'},
    {name:'choza4',x:6,z:20,dir:'south'}, {name:'caldero',x:18,z:20,dir:'south'},
    {name:'torre',x:0,z:10,dir:'west'}, {name:'totem',x:24,z:10,dir:'east'}
];

// Root plaza: the largest tent is unchanged at the centre. Six independent,
// rigid Jigsaw sockets place the other modules beyond its bounding box.
const plaza=new Template('choza3',25,18,21);
copyOriginal(plaza,'choza3',8,5);
for(let z=0;z<=20;z++) for(const x of [5,6,7,17,18,19]) plaza.path(x,z);
for(let x=5;x<=19;x++) for(const z of [2,3,4,16,17,18]) plaza.path(x,z);
for(let x=0;x<=5;x++) for(const z of [9,10,11]) plaza.path(x,z);
for(let x=19;x<=24;x++) for(const z of [9,10,11]) plaza.path(x,z);
for(let x=11;x<=13;x++) for(let z=15;z<=17;z++) plaza.path(x,z);
plaza.detail(10,17,'chest',{facing:'south',type:'single',waterlogged:'false'},chest());
plaza.detail(14,17,'hay_block',{axis:'y'});
plaza.detail(4,4,'lantern',{hanging:'false',waterlogged:'false'});
plaza.detail(20,16,'lantern',{hanging:'false',waterlogged:'false'});
plaza.detail(4,15,'mossy_cobblestone');
plaza.detail(20,5,'barrel',{facing:'up',open:'false'},barrel());
plaza.marker(12,17);
plaza.marker(6,10);
for(const socket of connectors) {
    plaza.connector(socket.x,socket.z,socket.dir,prefix+'plaza_'+socket.name,prefix+socket.name,prefix+'attach_'+socket.name);
}
plaza.write();

for(const {name} of connectors) {
    const original=Object.values(value(originals.get(name),'Regions'))[0].value;
    const [w,h,d]=coords(value(original,'Size')).map(Math.abs);
    const t=new Template(name,w+2,Math.max(h,18),d+2);
    copyOriginal(t,name,1,1);
    const north=name==='torre'||name==='totem';
    const cx=Math.floor((w+2)/2), edge=north?0:d+1;
    for(const x of [cx-1,cx,cx+1]) t.path(x,edge);
    t.connector(cx,edge,north?'north':'south',prefix+'attach_'+name,'minecraft:empty','minecraft:empty');
    t.detail(0,1,'mossy_cobblestone');
    t.detail(w+1,d,'lantern',{hanging:'false',waterlogged:'false'});
    if(name==='caldero') t.detail(0,d,'barrel',{facing:'up',open:'false'},barrel());
    else t.detail(0,d,'hay_block',{axis:'y'});
    // Keep markers clear of the Jigsaw connector; future goblins can use them at runtime.
    t.marker(cx+1,edge);
    t.write();
}

fs.mkdirSync(poolRoot,{recursive:true});
for(const name of NAMES) {
    const pool={fallback:'minecraft:empty',elements:[{weight:1,element:{element_type:'minecraft:single_pool_element',
        location:prefix+name,processors:'arcane_grimoires:goblin_camp_foundation',projection:'rigid'}}]};
    fs.writeFileSync(path.join(poolRoot,`${name}.json`),JSON.stringify(pool,null,2)+'\n');
}
