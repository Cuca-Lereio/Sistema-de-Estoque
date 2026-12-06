import {useId, type ReactNode} from 'react';

const desenhos:Record<string,ReactNode>={
  painel:<path d="m3 10 9-7 9 7M5 9v12h5v-7h4v7h5V9"/>,
  produtos:<path d="m12 3 9 5v9l-9 5-9-5V8l9-5Zm0 10v9M3 8l9 5 9-5"/>,
  movimentacoes:<path d="M3 7h17m-4-4 4 4-4 4M21 17H4m4-4-4 4 4 4"/>,
  categorias:<path d="M3 12 12 3h7l2 2v7l-9 9a2 2 0 0 1-3 0l-6-6a2 2 0 0 1 0-3Zm13-4h.01"/>,
  fornecedores:<><path d="M2 5h13v12H2zm13 4h4l3 4v4h-7"/><circle cx="6" cy="18" r="2"/><circle cx="18" cy="18" r="2"/></>,
  usuarios:<><circle cx="9" cy="7" r="3"/><path d="M3 21v-3a5 5 0 0 1 5-5h2a5 5 0 0 1 5 5v3M16 4a3 3 0 0 1 0 6m2 3a5 5 0 0 1 3 5v3"/></>,
  relatorios:<path d="M3 21h18M4 18v-5h4v5m2 0V8h4v10m2 0V3h4v15"/>,
  auditoria:<path d="m12 3 8 3v5c0 5-3 8-8 11-5-3-8-6-8-11V6l8-3Zm-3 9 2 2 4-4"/>,
  alerta:<><path d="M10.4 4.6 2.6 18a2 2 0 0 0 1.7 3h15.4a2 2 0 0 0 1.7-3L13.6 4.6a1.8 1.8 0 0 0-3.2 0ZM12 9v4"/><path d="M12 17h.01"/></>,
  valor:<><ellipse cx="12" cy="6" rx="8" ry="3"/><path d="M4 6v12c0 4 16 4 16 0V6M4 12c0 4 16 4 16 0"/></>,
  pilha:<path d="m12 3 10 5-10 5L2 8l10-5Zm-9 9 9 4 9-4M3 16l9 5 9-5"/>,
  busca:<><circle cx="10.5" cy="10.5" r="6.5"/><path d="m16 16 5 5"/></>,
  filtro:<path d="M3 4h18l-7 8v7l-4 2v-9L3 4Z"/>,
  calendario:<><rect x="3" y="6" width="18" height="15" rx="2"/><path d="M7 3v6m10-6v6M3 11h18"/></>,
  download:<path d="M12 3v12m-4-4 4 4 4-4M4 16v4h16v-4"/>,
  editar:<path d="m15 5 4 4M5 19l4-1L20 7l-4-4L5 14l-1 6Z"/>,
  mais:<path d="M12 4v16M4 12h16"/>,
  direita:<path d="M4 12h15m-5-5 5 5-5 5"/>,
  recarregar:<path d="M20 10a8 8 0 1 0-2 8m2-14v6h-6"/>,
  fechar:<path d="m6 6 12 12M18 6 6 18"/>,
};
export function Icone({nome,tamanho=22}:{nome:string;tamanho?:number}){
  return <svg width={tamanho} height={tamanho} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{desenhos[nome]??desenhos.produtos}</svg>;
}

export function Indicador({icone,titulo,valor,nota,alerta=false}:{icone:string;titulo:string;valor:ReactNode;nota?:string;alerta?:boolean}){
  return <article className={'cartao-indicador'+(alerta?' tem-alerta':'')}><span className="quadrado-icone"><Icone nome={icone} tamanho={27}/></span><div><span className="indicador-titulo">{titulo}</span><strong>{valor}</strong>{nota&&<small>{nota}</small>}</div></article>;
}

export function CabecalhoPainel({titulo,nota,icone,acao}:{titulo:string;nota?:string;icone?:string;acao?:ReactNode}){
  return <div className="cabecalho-painel"><div className="cabecalho-texto">{icone&&<Icone nome={icone}/>}<div><h2>{titulo}</h2>{nota&&<p className="suave pequeno">{nota}</p>}</div></div>{acao}</div>;
}

const cores=['#215d4d','#539777','#79ba8c','#a1cf63','#c5e39d','#e8dfa2'];
const moeda=(n:number)=>n.toLocaleString('pt-BR',{style:'currency',currency:'BRL'});
export function Distribuicao({categorias,totalCategorias}:{categorias:{nome:string;valor:string}[];totalCategorias:number}){
  const titulo=useId();
  const fatias=categorias.slice(0,6).map(c=>({nome:c.nome,valor:Number(c.valor)})).filter(c=>Number.isFinite(c.valor)&&c.valor>0);
  const total=fatias.reduce((s,v)=>s+v.valor,0);
  let acumulado=0;
  return total>0?<div className="distribuicao"><svg role="img" aria-labelledby={titulo} viewBox="0 0 200 200"><title id={titulo}>Participação no valor das categorias exibidas</title><circle cx="100" cy="100" r="78" stroke="#eef3ec" strokeWidth="24" fill="none"/>{fatias.map((f,i)=>{const parte=f.valor/total*100, offset=-acumulado;acumulado+=parte;return <circle key={f.nome} cx="100" cy="100" r="78" pathLength="100" transform="rotate(-90 100 100)" stroke={cores[i]} fill="none" strokeWidth="24" strokeDasharray={parte+' '+(100-parte)} strokeDashoffset={offset}/>})}<text x="100" y="98" textAnchor="middle" className="rosca-total">{moeda(total)}</text><text x="100" y="114" textAnchor="middle" className="rosca-rotulo">{totalCategorias>fatias.length?'Subtotal':'Total'}</text></svg><ul className="legenda-categoria">{fatias.map((f,i)=><li key={f.nome}><svg width="12" height="12" aria-hidden="true"><rect width="12" height="12" rx="3" fill={cores[i]}/></svg><span>{f.nome}</span><b>{(f.valor/total*100).toLocaleString('pt-BR',{maximumFractionDigits:1})}%</b></li>)}</ul></div>:<p className="vazio">Nenhum valor em estoque nas categorias exibidas.</p>;
}
