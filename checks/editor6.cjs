const fs=require('fs'),assert=require('assert');
let code=fs.readFileSync('app/src/main/assets/route.html','utf8').split('<script>')[1].split('</script>')[0].split('window.routeReady=true')[0];
const boot={routes:[{name:'A',speed:3,id:1,points:[[110,30],[111,30]]}],selected:'A'};
let mode=false,stored=JSON.stringify(boot.routes),click;
let Native={initial:()=>JSON.stringify(boot),save:data=>{if(mode==='error')throw Error();if(mode)stored=data;return mode}};
let document={querySelector:()=>({addEventListener:(e,f)=>{if(e==='click')click=f}})};
new Function('Native','document','assert','switchMode','saved','press',code+`
render=refresh=toast=()=>{};
let input;
ask=(a,b,c,d,e,cb)=>cb(input);
openEditor(current());
input='B';press('name');input=9;press('speed');changePoints(p=>p.push([112,30]));
assert.equal(draft.points.length,3);
press('undo');assert.equal(draft.points.length,2);assert.equal(draft.speed,9);
press('undo');assert.equal(draft.speed,3);assert.equal(draft.name,'B');
press('undo');assert.equal(draft.name,'A');assert(!dirty);
input='B';press('name');save();assert(dirty && page==='edit' && current().name==='A' && draft.name==='B');
switchMode('error');assert(!updateRow(1,{speed:18}));assert(!persist([],null));assert.equal(current().speed,3);
switchMode(true);save();assert(!dirty && page==='list' && current().name==='B');assert.equal(saved()[0].name,'B');
openEditor(null);input='C';changePoints(p=>p.push([111,30],[111,31]));switchMode(false);save();assert.equal(routes.length,1);assert(dirty);switchMode(true);save();assert.equal(routes.length,2);assert.equal(current().name,'C');
let switched=0;Native.useRoute=()=>switched++;
let actions;dialog=(title,msg,buttons)=>{actions=buttons};
const savedRoute=JSON.stringify(current());
openEditor(current());changePoints(pts=>pts.pop());leave('pos');
assert(dirty && actions[0][0]==='继续编辑' && actions[1][0]==='放弃');
actions[1][1]();assert(page==='list'&&!draft&&!dirty&&!undo.length&&switched===1);
assert.equal(JSON.stringify(current()),savedRoute);
openEditor(null);changePoints(pts=>pts.push([101,31]));leave('pos');actions[1][1]();
assert(page==='list'&&!draft&&!dirty&&!undo.length&&switched===2);
openEditor(null);navigate('pos');assert(page==='list'&&!draft&&switched===3);
openEditor(current());changePoints(pts=>pts.push([112,32]));leave('pos');actions[2][1]();
assert(page==='list'&&!draft&&current().points.length===3&&switched===4);
routes=[];chosen=undefined;openEditor(null);changePoints(pts=>pts.push([111,31]));leave('pos');actions[1][1]();
assert(page==='list'&&!route()&&!draft&&!dirty&&!undo.length&&switched===5);
const mapEl={getBoundingClientRect:()=>({left:0,top:0}),setPointerCapture:()=>{}};
document.querySelector=s=>s==='#map'?mapEl:{getBoundingClientRect:()=>({left:13,right:71,top:100,bottom:320})};
Native.world=(x,y)=>JSON.stringify([x,y]);
Native.project=()=>JSON.stringify([]);
toast=msg=>assert.fail(msg);
openEditor(null);wire();
function point(x,y,end=x){
 mapEl.onpointerdown({button:0,pointerId:1,clientX:x,clientY:y});
 mapEl.onpointerup({pointerId:1,clientX:end,clientY:y});
}
point(110,30);point(111,31);
for(let n=0;n<20;n++){
 point(40,245);point(72,245);point(79,245,75);press('move');
 point(50,125);point(150,150);press('add');
}
assert.equal(draft.points.length,2);
picked=0;extra=true;press('add');point(112,32);
assert.deepEqual(draft.points,[[110,30],[111,31],[112,32]]);
console.log('PASS toolbar, mode changes and append');
console.log('PASS leave editor: discard existing/new, clean exit and save before position');
console.log('PASS editor undo, save failure/exception, retry, create, update, delete rollback');
`)(Native,document,assert,v=>mode=v,()=>JSON.parse(stored),a=>click({target:{closest:()=>({dataset:{a}})}}));
