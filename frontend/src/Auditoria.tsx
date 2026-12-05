import {useEffect,useState,type FormEvent,Fragment} from 'react';
import {api} from './api';

const entidades:Record<string,string>={USUARIO:'Usuário',PRODUTO:'Produto',CATEGORIA:'Categoria',FORNECEDOR:'Fornecedor',MOVIMENTACAO:'Movimentação'};
const acoes:Record<string,string>={CRIAR:'Cadastro',ALTERAR:'Alteração',REDEFINIR_SENHA:'Redefinição de senha',AJUSTAR_ESTOQUE:'Ajuste de estoque'};
const perfis:Record<string,string>={ADMINISTRADOR:'Administrador',GESTOR:'Gestor',OPERADOR:'Operador'};
const campos:Record<string,string>={login:'Login',nome:'Nome',perfil:'Perfil',ativo:'Situação',sku:'SKU',categoriaId:'ID da categoria',fornecedorId:'ID do fornecedor',custoUnitario:'Custo unitário',estoqueMinimo:'Estoque mínimo',produtoId:'ID do produto',tipo:'Tipo',quantidade:'Quantidade',saldoAnterior:'Saldo anterior',saldoPosterior:'Saldo posterior'};
const tipos:Record<string,string>={AJUSTE_ENTRADA:'Ajuste de entrada',AJUSTE_SAIDA:'Ajuste de saída'};
type Evento={id:number;criadoEm:string;autorId:number|null;autorLogin:string|null;autorNome:string|null;autorPerfil:string|null;entidade:string;entidadeId:number;acao:string;antes:string|null;depois:string|null};
type Pagina={registros:Evento[];proximo:number|null};
type Filtro={entidade:string;acao:string;autor:string};
const inicial:Filtro={entidade:'',acao:'',autor:''};
function estado(texto:string|null):Record<string,unknown>{try{const v=texto?JSON.parse(texto):{};return v&&typeof v==='object'&&!Array.isArray(v)?v:{}}catch{return {}}}
function valor(k:string,v:unknown){if(v===undefined||v===null)return '—';if(typeof v==='boolean')return v?'Ativo':'Inativo';if(k==='perfil')return perfis[String(v)]??String(v);if(k==='tipo')return tipos[String(v)]??String(v);if(k==='custoUnitario')return Number(v).toLocaleString('pt-BR',{style:'currency',currency:'BRL'});return String(v)}

function alteracoes(v:Evento){
  const antes=estado(v.antes),depois=estado(v.depois);
  return Object.keys(campos).filter(k=>(k in antes||k in depois)&&(!v.antes||!v.depois||antes[k]!==depois[k])).map(k=>({k,antes:valor(k,antes[k]),depois:valor(k,depois[k])}));
}
function alvo(v:Evento){
  const antes=estado(v.antes),depois=estado(v.depois),nome=depois.nome??antes.nome;
  return typeof nome==='string'&&nome.trim()?nome:(entidades[v.entidade]??v.entidade)+' #'+v.entidadeId;
}
function resumo(v:Evento){
  const mudancas=alteracoes(v);
  if(v.acao==='REDEFINIR_SENHA')return 'Senha redefinida · sessões revogadas';
  if(v.acao==='CRIAR')return 'Novo cadastro';
  if(v.acao==='AJUSTAR_ESTOQUE'){const d=estado(v.depois);return (tipos[String(d.tipo)]??'Ajuste')+' · saldo '+String(d.saldoAnterior??'—')+' → '+String(d.saldoPosterior??'—')}
  if(mudancas.length===1){const m=mudancas[0];return campos[m.k]+': '+m.antes+' → '+m.depois}
  return mudancas.length?mudancas.length+' campos alterados': 'Operação registrada';
}
function IconeEvento({acao}:{acao:string}){
  return <svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{acao==='CRIAR'?<><rect x="4" y="4" width="16" height="16" rx="3"/><path d="M12 8v8M8 12h8"/></>:acao==='REDEFINIR_SENHA'?<><circle cx="8" cy="8" r="4"/><path d="m11 11 9 9m-4-4 3-3m-6 0 3-3"/></>:acao==='AJUSTAR_ESTOQUE'?<><path d="M3 7h17m-4-4 4 4-4 4M21 17H4m4-4-4 4 4 4"/></>:<><path d="m15 5 4 4M5 19l4-1L20 7l-4-4L5 14l-1 6Z"/></>}</svg>
}
function estiloAcao(acao:string){return acao==='CRIAR'?'audit-criar':acao==='REDEFINIR_SENHA'?'audit-senha':acao==='AJUSTAR_ESTOQUE'?'audit-ajuste':'audit-alterar'}
function Detalhes({evento}:{evento:Evento}){
  const mudancas=alteracoes(evento);
  return <div className="auditoria-detalhes" id={'evento-'+evento.id}><div className="audit-meta"><div><p className="sobretitulo">DETALHES DO EVENTO #{evento.id}</p><h3>{alvo(evento)}</h3></div><span className="suave pequeno">{evento.autorPerfil?perfis[evento.autorPerfil]:'Sem ator de aplicação'}</span></div>{evento.acao==='REDEFINIR_SENHA'?<p>Senha redefinida e sessões revogadas. Nenhum valor de senha é registrado.</p>:mudancas.length?<div className="audit-comparacoes">{mudancas.map(m=><div className="audit-comparacao" key={m.k}><b>{campos[m.k]}</b><div className="audit-valores"><div className="audit-antes"><small>ANTES</small><span>{m.antes}</span></div><span className="audit-seta" aria-hidden="true">→</span><div className="audit-depois"><small>DEPOIS</small><strong>{m.depois}</strong></div></div></div>)}</div>:<p>Nenhuma mudança nos campos exibidos. A operação foi registrada.</p>}</div>
}
export default function Auditoria({versao,tratar}:{versao:number;tratar:(e:unknown)=>void}){
  const [f,F]=useState<Filtro>(inicial),[aplicado,A]=useState<Filtro>(inicial),[antes,B]=useState(0),[pilha,H]=useState<number[]>([]),[dados,D]=useState<Pagina|null>(null),[carregando,C]=useState(true),[aberto,E]=useState<number|null>(null),[revisao,R]=useState(0);
  useEffect(()=>{let vivo=true;C(true);E(null);const q=new URLSearchParams({antesDe:String(antes),limite:'50'});Object.entries(aplicado).forEach(([k,v])=>{if(v.trim())q.set(k,v.trim())});api<Pagina>('/admin/auditoria?'+q).then(d=>{if(vivo)D(d)}).catch(e=>{if(vivo){D(null);tratar(e)}}).finally(()=>{if(vivo)C(false)});return()=>{vivo=false}},[aplicado,antes,versao,revisao]);
  function filtrar(e:FormEvent){e.preventDefault();D(null);A({...f});B(0);H([]);R(v=>v+1)}
  function limpar(){F(inicial);D(null);A(inicial);B(0);H([]);R(v=>v+1)}
  return <><p className="suave">Histórico de alterações administrativas registradas desde a instalação da versão 0.6.0.</p><section className="painel"><h2>Filtrar registros</h2><form className="grade-form filtros-audit" onSubmit={filtrar}><label>Entidade<select value={f.entidade} onChange={e=>F({...f,entidade:e.target.value})}><option value="">Todas</option>{Object.entries(entidades).map(([k,v])=><option key={k} value={k}>{v}</option>)}</select></label><label>Ação<select value={f.acao} onChange={e=>F({...f,acao:e.target.value})}><option value="">Todas</option>{Object.entries(acoes).map(([k,v])=><option key={k} value={k}>{v}</option>)}</select></label><label>Login do autor<input value={f.autor} maxLength={80} placeholder="Ex.: admin" onChange={e=>F({...f,autor:e.target.value})}/></label><div className="acoes"><button className="primario" disabled={carregando}>Aplicar filtros</button><button type="button" disabled={carregando} onClick={limpar}>Limpar filtros</button>{JSON.stringify(f)!==JSON.stringify(aplicado)&&<span className="suave pequeno">Filtros ainda não aplicados.</span>}</div></form></section><section className="painel"><div className="cabecalho-painel"><h2>Registro de auditoria</h2>{dados&&<span className="suave pequeno">{dados.registros.length} {dados.registros.length===1?'evento':'eventos'} nesta página</span>}</div>{carregando&&<p role="status" className="suave pequeno">Carregando registros…</p>}{dados&&<>{dados.registros.length?<div className="rolagem"><table className="audit-tabela"><thead><tr>{['Data e hora','Autor','Ação','Registro e alteração','Detalhes'].map(v=><th key={v}>{v}</th>)}</tr></thead><tbody>{dados.registros.map(v=><Fragment key={v.id}><tr className={aberto===v.id?'audit-aberto':undefined}><td className="audit-data">{new Date(v.criadoEm).toLocaleDateString('pt-BR')}<small className="detalhe">{new Date(v.criadoEm).toLocaleTimeString('pt-BR')}</small></td><td><b>{v.autorNome??'Sistema / sem ator'}</b>{v.autorLogin&&<small className="detalhe">{v.autorLogin}</small>}</td><td><span className={'audit-acao '+estiloAcao(v.acao)}><IconeEvento acao={v.acao}/>{acoes[v.acao]??v.acao}</span></td><td className="audit-registro"><b>{alvo(v)}</b><small className="detalhe">{entidades[v.entidade]} #{v.entidadeId}</small><span className="audit-resumo">{resumo(v)}</span></td><td><button className="audit-detalhe-botao" type="button" aria-expanded={aberto===v.id} aria-controls={aberto===v.id?'evento-'+v.id:undefined} onClick={()=>E(aberto===v.id?null:v.id)}>{aberto===v.id?'Fechar':'Ver detalhes'}<span aria-hidden="true">{aberto===v.id?'⌃':'⌄'}</span></button></td></tr>{aberto===v.id&&<tr><td colSpan={5}><Detalhes evento={v}/></td></tr>}</Fragment>)}</tbody></table></div>:<div className="audit-vazio"><svg viewBox="0 0 24 24" width="34" height="34" fill="none" stroke="currentColor" strokeWidth="1.5" aria-hidden="true"><path d="M12 3 4 6v6c0 5 8 9 8 9s8-4 8-9V6Z"/><path d="m8 12 3 3 5-6"/></svg><b>Nenhum evento encontrado</b><p>{Object.values(aplicado).some(v=>v.trim())?'Experimente limpar os filtros.':'As alterações administrativas realizadas a partir da versão 0.6.0 aparecerão aqui.'}</p></div>}<div className="acoes"><button disabled={!pilha.length||carregando} onClick={()=>{B(pilha[pilha.length-1]);H(v=>v.slice(0,-1))}}>Anterior</button><span className="suave pequeno">Página {pilha.length+1}</span><button disabled={dados.proximo===null||carregando} onClick={()=>{if(dados.proximo!==null){H(v=>[...v,antes]);B(dados.proximo)}}}>Próxima</button></div></>}</section></>;
}
