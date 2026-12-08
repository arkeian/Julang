#!/usr/bin/env node
// Only bundled, synthetic data; never accepts a legacy/private input path.
const fs=require('node:fs'),path=require('node:path');
const migration=require('../../dist/src/community/migration.js');
const fixture=JSON.parse(fs.readFileSync(path.resolve(__dirname,'../../../fixtures/community/legacy-synthetic.json'),'utf8'));
const adapters={placeAllowed:id=>id==='indomaret_synthetic',mediaAllowed:()=>false};
const mode=process.argv[2]||'dry-run';
try {
 if(mode==='dry-run')console.log(JSON.stringify(migration.dryRunSynthetic(fixture,adapters),null,2));
 else if(mode==='apply') {const dir=fs.mkdtempSync('/tmp/w06-community-');const file=path.join(dir,'synthetic.sqlite');console.log(JSON.stringify({file,...migration.applySynthetic(file,fixture,adapters)},null,2));}
 else if(mode==='rollback'&&process.argv[3])console.log(JSON.stringify(migration.rollbackSynthetic(process.argv[3]),null,2));
 else throw new Error('Usage: fixture-migration.cjs dry-run | apply | rollback /tmp/w06-community-*/synthetic.sqlite');
}catch(e){console.error(e.message);process.exitCode=1;}
