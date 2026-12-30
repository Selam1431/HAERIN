import { VESSEL_IMAGES, VESSEL_NAMES } from '../content/studio';
import type { Piece, Stage } from '../lib/stages';
import { place } from '../lib/stages';
import { photoKey, smallPhoto } from '../content/photos';

/** One ingredient's real photograph as a small round dish, or its name if we have none. */
export const Dish = ({ piece }: { piece: Piece }) => {
  const key = photoKey(piece.ingredient.products[0]?.imageUrl);
  return key ? (
    <img src={smallPhoto(key)} alt="" />
  ) : (
    <span className="dname">{piece.ingredient.name}</span>
  );
};

/** What is in the pan, bowl or board at one step. */
export const Vessel = ({
  stage,
  placed,
  onTake,
}: {
  stage: Stage;
  placed: string[];
  onTake?: (piece: Piece) => void;
}) => {
  const carried = stage.carried.filter((p) => placed.includes(p.id));
  const fresh = stage.pieces.filter((p) => placed.includes(p.id));
  const all = [...carried, ...fresh];
  return (
    <div className={`vessel ${stage.vessel}`}>
      <img src={VESSEL_IMAGES[stage.vessel]} alt="" className="vimg" />
      <div className="vin">
        {all.map((piece, i) => {
          const { x, y, size } = place(i, all.length);
          const style = { left: `${x}%`, top: `${y}%`, width: `${size}%` };
          const mine = onTake && fresh.includes(piece);
          return mine ? (
            <button
              key={piece.id}
              type="button"
              className="dish"
              style={style}
              onClick={() => onTake(piece)}
              aria-label={`Take out the ${piece.ingredient.name.toLowerCase()}`}
            >
              <Dish piece={piece} />
            </button>
          ) : (
            <span key={piece.id} className="dish" style={style}>
              <Dish piece={piece} />
            </span>
          );
        })}
      </div>
      <p className="vname">{VESSEL_NAMES[stage.vessel]}</p>
    </div>
  );
};
