import {useEffect,useState,type FormEvent,useRef} from 'react';
import {api} from './api';
import {CabecalhoPainel,Icone} from './Interface';

const entidades:Record<string,string>={USUARIO:'Usuário',PRODUTO:'Produto',CATEGORIA:'Categoria',FORNECEDOR:'Fornecedor',MOVIMENTACAO:'Movimentação'};
const acoes:Record<string,string>={CRIAR:'Cadastro',ALTERAR:'Alteração',REDEFINIR_SENHA:'Redefinição de senha',AJUSTAR_ESTOQUE:'Ajuste de estoque',EXCLUIR:'Exclusão'};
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
  if(v.acao==='EXCLUIR')return 'Categoria excluída definitivamente';
  if(v.acao==='AJUSTAR_ESTOQUE'){const d=estado(v.depois);return (tipos[String(d.tipo)]??'Ajuste')+' · saldo '+String(d.saldoAnterior??'—')+' → '+String(d.saldoPosterior??'—')}
  if(mudancas.length===1){const m=mudancas[0];return campos[m.k]+': '+m.antes+' → '+m.depois}
  return mudancas.length?mudancas.length+' campos alterados': 'Operação registrada';
}
function estiloAcao(acao:string){return acao==='EXCLUIR'?'audit-excluir':acao==='CRIAR'?'audit-criar':acao==='REDEFINIR_SENHA'?'audit-senha':acao==='AJUSTAR_ESTOQUE'?'audit-ajuste':'audit-alterar'}
const dataEvento=(v:string)=>new Date(v).toLocaleString('pt-BR',{dateStyle:'short',timeStyle:'short'});
const iconeEntidade:Record<string,string>={PRODUTO:'produtos',CATEGORIA:'categorias',FORNECEDOR:'fornecedores',USUARIO:'usuarios',MOVIMENTACAO:'movimentacoes'};
function Detalhes({evento,fechar}:{evento:Evento;fechar:()=>void}){
  const mudancas=alteracoes(evento);
  const antes=estado(evento.antes),depois=estado(evento.depois);
  const chaves=Object.keys(campos).filter(k=>k in antes||k in depois);
  const alteradas=new Set(mudancas.map(m=>m.k));
  return <section className="painel audit-detalhes" id="detalhes-auditoria" aria-labelledby="tit-detalhes" onKeyDown={e=>{if(e.key==='Escape')fechar()}}>
    <div className="cabecalho-painel"><h2 id="tit-detalhes" tabIndex={-1}>Detalhes da auditoria</h2><button className="icone-botao" onClick={fechar} aria-label="Fechar detalhes"><Icone nome="fechar" tamanho={18}/></button></div>
    <div className="audit-destaque"><Icone nome={iconeEntidade[evento.entidade]}/><div><b>{entidades[evento.entidade]??evento.entidade} · {acoes[evento.acao]??evento.acao}</b><small>{dataEvento(evento.criadoEm)} · {evento.autorLogin??'Sistema'}</small></div></div>
    <dl className="audit-meta"><dt>Registro</dt><dd>{alvo(evento)}</dd><dt>Descrição</dt><dd>{resumo(evento)}</dd><dt>Autor</dt><dd>{evento.autorNome??'Sistema / sem ator'}{evento.autorPerfil?' · '+(perfis[evento.autorPerfil]??evento.autorPerfil):''}</dd><dt>Identificador</dt><dd>#{evento.entidadeId}</dd></dl>
    {evento.acao==='REDEFINIR_SENHA'?<p className="suave pequeno">Senha redefinida e sessões revogadas. Nenhum valor de senha é registrado.</p>:chaves.length?<><h3>Comparativo de alterações</h3><div className="audit-quadros">{([{titulo:'Antes',dados:antes,classe:'audit-antes'},{titulo:'Depois',dados:depois,classe:'audit-depois'}]).map(lado=><section className={lado.classe} key={lado.titulo}><h4>{lado.titulo}</h4><dl>{chaves.map(k=><div key={k}><dt>{campos[k]}</dt><dd className={alteradas.has(k)?'valor-alterado':undefined}>{valor(k,lado.dados[k])}</dd></div>)}</dl></section>)}</div>
    <h3>Campos alterados ({mudancas.length})</h3><ul className="audit-mudancas">{mudancas.map(m=><li key={m.k}><b>{campos[m.k]}</b><span>{m.antes} <span aria-hidden="true">→</span> <strong>{m.depois}</strong></span></li>)}</ul></>:<p className="suave pequeno">Nenhuma mudança nos campos exibidos.</p>}
  </section>;
}
export default function Auditoria({versao,tratar}:{versao:number;tratar:(e:unknown)=>void}){
  const [f,F]=useState<Filtro>(inicial),[aplicado,A]=useState<Filtro>(inicial),[antes,B]=useState(0),[pilha,H]=useState<number[]>([]),[dados,D]=useState<Pagina|null>(null),[carregando,C]=useState(true),[aberto,E]=useState<number|null>(null),[revisao,R]=useState(0),[limite,L]=useState(10);
  const gatilho=useRef<HTMLButtonElement|null>(null);
  useEffect(()=>{let vivo=true;C(true);E(null);const q=new URLSearchParams({antesDe:String(antes),limite:String(limite)});Object.entries(aplicado).forEach(([k,v])=>{if(v.trim())q.set(k,v.trim())});api<Pagina>('/admin/auditoria?'+q).then(d=>{if(vivo)D(d)}).catch(e=>{if(vivo){D(null);tratar(e)}}).finally(()=>{if(vivo)C(false)});return()=>{vivo=false}},[aplicado,antes,versao,revisao,limite]);
  function filtrar(e:FormEvent){e.preventDefault();D(null);A({...f});B(0);H([]);R(v=>v+1)}
  function limpar(){F(inicial);D(null);A(inicial);B(0);H([]);R(v=>v+1)}
  const evento=dados?.registros.find(v=>v.id===aberto);
  function fechar(){E(null);gatilho.current?.focus();}
  useEffect(()=>{if(evento)document.getElementById('tit-detalhes')?.focus();},[evento?.id]);
  return <><section className="painel filtros-auditoria" aria-label="Filtros de auditoria"><form className="grade-form filtros-audit" onSubmit={filtrar}><label><span className="rotulo-icone"><Icone nome="pilha" tamanho={17}/>Entidade</span><select value={f.entidade} onChange={e=>F({...f,entidade:e.target.value})}><option value="">Todas</option>{Object.entries(entidades).map(([k,v])=><option key={k} value={k}>{v}</option>)}</select></label><label><span className="rotulo-icone"><Icone nome="categorias" tamanho={17}/>Ação</span><select aria-label="Ação" value={f.acao} onChange={e=>F({...f,acao:e.target.value})}><option value="">Todas</option>{Object.entries(acoes).map(([k,v])=><option key={k} value={k}>{v}</option>)}</select></label><label><span className="rotulo-icone"><Icone nome="usuarios" tamanho={17}/>Login do autor</span><input value={f.autor} maxLength={80} placeholder="Ex.: admin" onChange={e=>F({...f,autor:e.target.value})}/></label><div className="acoes"><button className="primario" disabled={carregando}>Aplicar filtros</button><button type="button" disabled={carregando} onClick={limpar}>Limpar filtros</button>{JSON.stringify(f)!==JSON.stringify(aplicado)&&<span className="suave pequeno">Filtros ainda não aplicados.</span>}</div></form></section>
    <div className={'grade-auditoria'+(evento?' com-detalhe':'')}>
    <section className="painel audit-lista"><CabecalhoPainel titulo="Registros de auditoria" nota={dados?dados.registros.length+' '+(dados.registros.length===1?'registro':'registros')+' nesta página':undefined}/>
      {carregando&&<p role="status" className="vazio">Carregando registros…</p>}
      {dados&&<>{dados.registros.length?<div className="rolagem"><table className="audit-tabela"><thead><tr>{['Data e hora','Entidade','Ação','Autor','Descrição',''].map(v=><th key={v} scope="col">{v}</th>)}</tr></thead><tbody>{dados.registros.map(v=><tr key={v.id} className={aberto===v.id?'audit-aberto':undefined}>
      <td className="audit-data">{dataEvento(v.criadoEm)}</td><td><span className={'audit-entidade entidade-'+v.entidade.toLowerCase()}><Icone nome={iconeEntidade[v.entidade]} tamanho={15}/>{entidades[v.entidade]??v.entidade}</span></td>
      <td><span className={'audit-acao '+estiloAcao(v.acao)}>{acoes[v.acao]??v.acao}</span></td><td>{v.autorLogin??v.autorNome??'Sistema'}</td>
      <td><b>{alvo(v)}</b><small className="detalhe">{resumo(v)}</small></td><td><button className="icone-botao" type="button" title="Ver detalhes" aria-label={'Ver detalhes de '+alvo(v)+' ('+v.id+')'} aria-expanded={aberto===v.id} aria-controls={aberto===v.id?'detalhes-auditoria':undefined} onClick={e=>{if(aberto===v.id){fechar();return;}gatilho.current=e.currentTarget;E(v.id);}}><Icone nome="direita" tamanho={17}/></button></td></tr>)}</tbody></table></div>:<p className="vazio">Nenhum evento encontrado.</p>}
      <div className="paginacao"><label>Por página<select value={limite} onChange={e=>{L(Number(e.target.value));B(0);H([]);}}>{[10,20,50].map(n=><option key={n}>{n}</option>)}</select></label><div className="acoes"><button disabled={!pilha.length||carregando} onClick={()=>{B(pilha[pilha.length-1]);H(v=>v.slice(0,-1))}}>Anterior</button><span className="pagina-atual" aria-live="polite">{pilha.length+1}</span><button disabled={dados.proximo===null||carregando} onClick={()=>{if(dados.proximo!==null){H(v=>[...v,antes]);B(dados.proximo)}}}>Próxima</button></div></div></>}
    </section>
    {evento&&<Detalhes evento={evento} fechar={fechar}/>}</div></>;
}
