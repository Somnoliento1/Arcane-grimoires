// Rebuild the two younger rigs and the voxel eggs from the adult geometry. Run with Node.
const fs = require('node:fs'), path = require('node:path'), zlib = require('node:zlib');
const assets = path.join(__dirname,'../src/main/resources/assets/arcane_grimoires');
const save = (file, data) => fs.writeFileSync(path.join(assets,file), Buffer.isBuffer(data) ? data :
    JSON.stringify(data, (_,x) => typeof x === 'number' ? +x.toFixed(4) : x));

// Preserve the skeleton and atlas coordinates so the original clips work at every age.
for (const stage of ['baby','juvenile']) {
    const model = JSON.parse(fs.readFileSync(path.join(assets,'geo/wyvern.geo.json')));
    const geo = model['minecraft:geometry'][0], baby = stage === 'baby';
    geo.description.identifier += '_'+stage;
    const head = geo.bones.find(b=>b.name==='head');
    if (head.cubes.length !== 104) throw Error('Check the adult horn and eye indices');
    for (const b of geo.bones) {
        const n = b.name;
        const transform = ([x,y,z]) => {
            if (n==='head' || n==='jaw') {
                // A short, blunt muzzle, broad cheeks and a high, rounded brow.
                return [x*(baby?1.54:1.12), 36.8+(y-36.8)*(baby?1.47:1.1), -33+(z+33)*(baby?.81:.96)];
            }
            if (n.startsWith('tail_')) z = 20+(z-20)*(baby?.56:.82);
            if (n.startsWith('wing_')) {
                const p = Math.sign(b.pivot[0])*5.7;
                x=p+(x-p)*(baby?.79:.94);
                z=-7+(z+7)*(baby?.78:.94);
            }
            if (baby && ['chest_flex','body','hips_flex'].includes(n)) x*=1.11;
            return [x,y,z];
        };
        b.cubes = b.cubes.filter((c,i)=>{
            if (n==='head') {
                const horn = i>=43 && i<53 || i>=72 && i<82;
                if (horn) return baby ? [43,72].includes(i) : [43,44,45,72,73,74].includes(i);
                if (i>=101 || baby && (i>=10 && i<24 || i>=29 && i<43 || i>=58 && i<72 || i>=87 && i<101)) return false;
                if (baby && [8,27,56,85].includes(i)) return false;
                if (baby && [6,7,25,26,54,55,83,84].includes(i)) {
                    const sign = Math.sign(c.origin[0]);
                    if ([6,25].includes(i)) {
                        c.size=[.85,3.64,4.4]; c.origin=[sign===1?5.52:-6.37,36.24,-40.65];
                    } else if ([7,26].includes(i)) {
                        c.size=[.32,3.05,3.8]; c.origin=[sign===1?6.2:-6.52,36.52,-40.37];
                    } else if ([54,83].includes(i)) {
                        c.size=[.28,2.76,2.76];c.origin=[sign===1?6.4:-6.68,36.7,-40.25];
                    } else {
                        c.size=[.18,.96,1.09];c.origin=[sign===1?6.62:-6.8,38.46,-40.06];
                    }
                }
            }
            if (baby && n==='jaw' && ![0,1,2,3,16,29].includes(i)) return false;
            if (n==='covered_spines' && (baby || i%3!==0)) return false;
            if (n.startsWith('neck_') && i>=4 && ![7,11].includes(i) && (baby || ![4,8,12].includes(i))) return false;
            if (n.startsWith('tail_') && i>=(baby?3:5)) return false;
            if (baby && (n==='body' && i>=8 && i<=10 || n==='chest_flex' && [7,8,9,15,16,17].includes(i))) return false;
            if (baby && n.endsWith('_upper') && i>=3) return false;
            return true;
        });
        for (const c of b.cubes) {
            const end=transform(c.origin.map((x,i)=>x+c.size[i]));
            c.origin=transform(c.origin);
            c.size=end.map((x,i)=>x-c.origin[i]);
            if (c.pivot) c.pivot=transform(c.pivot);
        }
        b.pivot=transform(b.pivot);
    }
    save('geo/wyvern_'+stage+'.geo.json',model);
}

// A stepped ovoid with an octagonal silhouette, UVs continuous across shell tiers.
const elements=[];
for (let y=0; y<16; y++) {
    const r=[3,4.5,5.25,5.8,6.1,6.2,6.15,6,5.75,5.4,5.1,4.7,4.2,3.6,2.9,1.75][y];
    const width = z=>Math.round(Math.sqrt(Math.max(0,r*r-(z-7.5)**2))*2)/2;
    for (let z=0;z<16;z++) {
        let w=width(z);
        if (!w) continue;
        let start=z;
        while(z<15 && width(z+1)===w) z++;
        const faces={};
        for (let side of ['north','south','east','west','up','down']) faces[side]={texture:'#shell'};
        elements.push({from:[8-w,y,start],to:[8+w,y+1,z+1],faces});
    }
}
save('models/item/wyvern_egg.json',{parent:'minecraft:block/block',elements,display:{
    gui:{rotation:[16,32,0],scale:[.93,.93,.93]},
    firstperson_righthand:{rotation:[0,25,0],translation:[0,2,0],scale:[.47,.47,.47]},
    thirdperson_righthand:{translation:[0,3,1],scale:[.52,.52,.52]},
    ground:{translation:[0,3,0],scale:[.5,.5,.5]}
}});

const palettes={
    ash:[[45,40,54],[150,113,255],[230,244,255]],
    crimson:[[64,35,34],[255,74,12],[255,229,100]],
    moss:[[27,50,32],[100,220,36],[230,255,130]],
    azure:[[25,44,68],[28,142,250],[147,250,255]]
};
for(const [id,[base,vein,light]] of Object.entries(palettes)) {
    const name='wyvern_egg_'+id, texture='arcane_grimoires:item/'+name;
    save('models/item/'+name+'.json',{parent:'arcane_grimoires:item/wyvern_egg', textures:{shell:texture,particle:texture}});
    // Irregular overlapping obsidian scales and glowing hairline seams.
    const pixels=Buffer.alloc(64*64*4);
    for(let y=0;y<64;y++)for(let x=0;x<64;x++){
        const u=x+1.7*Math.sin(y*.31+x*.16)+.68*Math.sin(y*.8);
        const v=y+2*Math.sin(x*.22)+.67*Math.sin(x*.85+y*.24);
        const a=(u+v*.46)/12, b=(u-v*.46)/12;
        const d=Math.min(Math.abs(a-Math.round(a)),Math.abs(b-Math.round(b)))*12;
        const heat=Math.max(0,Math.min(1,.65+.48*Math.sin(x*.48+y*.22)+.28*Math.sin(.34*y-.16*x)));
        const noise=(x*391+y*177+x*y*23)%17-8;
        const shade=.65+.24*Math.cos(a*6.28)+.28*Math.sin(b*6.28)+.6*(1-y/64);
        for(let k=0;k<3;k++) {
            let c=base[k]*shade+noise+vein[k]*heat*Math.exp(-.95*d)*.56;
            if(d<.61)c=vein[k]*(.26+.74*heat);
            if(d<.26 && heat>.76)c=light[k];
            pixels[(x+y*64)*4+k]=Math.max(0,Math.min(255,c));
        }
        pixels[(x+y*64)*4+3]=255;
    }
    save('textures/item/'+name+'.png',png(64,64,pixels));
}


function png(w,h,pix){
 let crc=Array.from({length:256},(_,k)=>{for(let i=0;i<8;i++)k=k&1?0xedb88320^(k>>>1):k>>>1;return k});
 const chunk=(type,data)=>{let buf=Buffer.alloc(data.length+12);buf.writeUInt32BE(data.length);buf.write(type,4);data.copy(buf,8);let c=-1;for(let v of buf.subarray(4,-4))c=crc[(c^v)&255]^(c>>>8);buf.writeUInt32BE((c^-1)>>>0,buf.length-4);return buf};
 let head=Buffer.from([0,0,0,0,0,0,0,0,8,6,0,0,0]);head.writeUInt32BE(w);head.writeUInt32BE(h,4);
 let rows=Buffer.alloc((w*4+1)*h);for(let y=0;y<h;y++)pix.copy(rows,y*(w*4+1)+1,y*w*4,(y+1)*w*4);
 return Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',head),chunk('IDAT',zlib.deflateSync(rows)),chunk('IEND',Buffer.alloc(0))])
}


