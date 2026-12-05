import {useId} from 'react';
const meses=['Janeiro','Fevereiro','Março','Abril','Maio','Junho','Julho','Agosto','Setembro','Outubro','Novembro','Dezembro'];
const dois=(n:number)=>String(n).padStart(2,'0');
export default function CampoData({nome,valor,alterar,anoMax}:{nome:string;valor:string;alterar:(v:string)=>void;anoMax:number}){
  const id=useId(),[ano,mes,dia]=valor.split('-').map(Number);
  const total=(a:number,m:number)=>new Date(Date.UTC(a,m,0)).getUTCDate();
  function mudar(a:number,m:number,d:number){alterar(a+'-'+dois(m)+'-'+dois(Math.min(d,total(a,m))))}
  return <fieldset className="campo-data"><legend>{nome}</legend><div className="data-partes"><label htmlFor={id+'d'}>Dia<select id={id+'d'} value={dia} onChange={e=>mudar(ano,mes,Number(e.target.value))}>{Array.from({length:total(ano,mes)},(_,i)=><option key={i} value={i+1}>{dois(i+1)}</option>)}</select></label><label htmlFor={id+'m'}>Mês<select id={id+'m'} value={mes} onChange={e=>mudar(ano,Number(e.target.value),dia)}>{meses.map((v,i)=><option key={v} value={i+1}>{v}</option>)}</select></label><label htmlFor={id+'a'}>Ano<select id={id+'a'} value={ano} onChange={e=>mudar(Number(e.target.value),mes,dia)}>{Array.from({length:anoMax-1999},(_,i)=><option key={i} value={anoMax-i}>{anoMax-i}</option>)}</select></label></div></fieldset>
}
