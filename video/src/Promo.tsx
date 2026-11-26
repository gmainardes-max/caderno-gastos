import {linearTiming, TransitionSeries} from '@remotion/transitions';
import {fade} from '@remotion/transitions/fade';
import {slide} from '@remotion/transitions/slide';
import {useVideoConfig} from 'remotion';
import './fonts';
import {Budget} from './scenes/Budget';
import {Capture} from './scenes/Capture';
import {Hook} from './scenes/Hook';
import {Outro} from './scenes/Outro';

export const Promo = () => {
  const {fps} = useVideoConfig();
  return (
    <TransitionSeries>
      <TransitionSeries.Sequence name="Abertura" durationInFrames={3 * fps}>
        <Hook style={{backgroundColor: '#0b1220', flexDirection: 'column', justifyContent: 'center', alignItems: 'center', fontFamily: 'Inter, sans-serif'}} />
      </TransitionSeries.Sequence>
      <TransitionSeries.Transition presentation={fade()} timing={linearTiming({durationInFrames: 15})} />
      <TransitionSeries.Sequence name="Cartão" durationInFrames={3.5 * fps}>
        <Capture
          label="Compra no cartão"
          sender="Bradesco Cartões"
          message="COMPRA APROVADA NO CARTAO FINAL 1234 — R$ 42,90 PADARIA CENTRAL"
          store="Padaria Central"
          category="Alimentação"
          amount="−R$ 42,90"
          amountColor="#dc2626"
          style={{backgroundColor: '#0b1220', justifyContent: 'center', alignItems: 'center', fontFamily: 'Inter, sans-serif'}}
        />
      </TransitionSeries.Sequence>
      <TransitionSeries.Transition presentation={slide({direction: 'from-right'})} timing={linearTiming({durationInFrames: 15})} />
      <TransitionSeries.Sequence name="Pix" durationInFrames={3.5 * fps}>
        <Capture
          label="Pix recebido"
          sender="Bradesco"
          message="Você recebeu um Pix de R$ 250,00 de Maria S."
          store="Maria S."
          category="Entrada"
          amount="+R$ 250,00"
          amountColor="#16a34a"
          style={{backgroundColor: '#0b1220', justifyContent: 'center', alignItems: 'center', fontFamily: 'Inter, sans-serif'}}
        />
      </TransitionSeries.Sequence>
      <TransitionSeries.Transition presentation={fade()} timing={linearTiming({durationInFrames: 15})} />
      <TransitionSeries.Sequence name="Orçamento" durationInFrames={3.5 * fps}>
        <Budget style={{backgroundColor: '#0b1220', flexDirection: 'column', justifyContent: 'center', alignItems: 'center', fontFamily: 'Inter, sans-serif'}} />
      </TransitionSeries.Sequence>
      <TransitionSeries.Transition presentation={fade()} timing={linearTiming({durationInFrames: 15})} />
      <TransitionSeries.Sequence name="Encerramento" durationInFrames={3 * fps}>
        <Outro style={{backgroundColor: '#0b1220', flexDirection: 'column', justifyContent: 'center', alignItems: 'center', fontFamily: 'Inter, sans-serif', whiteSpace: 'pre-line'}} />
      </TransitionSeries.Sequence>
    </TransitionSeries>
  );
};
