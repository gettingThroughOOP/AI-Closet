package com.example.aiclosetapp

import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView

import androidx.recyclerview.widget.RecyclerView

import com.example.aiclosetapp.database.ClothingEntity
import com.example.aiclosetapp.database.SavedOutfitEntity

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SavedOutfitAdapter(
    private var outfits: List<SavedOutfitEntity>,
    private var clothingItems: List<ClothingEntity>,
    private val onDeleteClick: (SavedOutfitEntity) -> Unit
) : RecyclerView.Adapter<SavedOutfitAdapter.OutfitViewHolder>() {

    private var clothingMap: Map<Long, ClothingEntity> =
        clothingItems.associateBy { it.id }

    // ---------------------------------------------------------
    // VIEW HOLDER
    // ---------------------------------------------------------

    inner class OutfitViewHolder(itemView: View) :
        RecyclerView.ViewHolder(itemView) {

        val tvOutfitEvent: TextView =
            itemView.findViewById(R.id.tvOutfitEvent)

        val tvOutfitWeather: TextView =
            itemView.findViewById(R.id.tvOutfitWeather)

        val tvOutfitDate: TextView =
            itemView.findViewById(R.id.tvOutfitDate)

        val layoutRegularOutfit: View =
            itemView.findViewById(R.id.layoutRegularOutfit)

        val layoutDressOutfit: View =
            itemView.findViewById(R.id.layoutDressOutfit)

        val ivTop: ImageView =
            itemView.findViewById(R.id.ivTop)

        val ivBottom: ImageView =
            itemView.findViewById(R.id.ivBottom)

        val ivDress: ImageView =
            itemView.findViewById(R.id.ivDress)

        val ivShoes: ImageView =
            itemView.findViewById(R.id.ivShoes)

        val ivOuterwear: ImageView =
            itemView.findViewById(R.id.ivOuterwear)

        val tvTopName: TextView =
            itemView.findViewById(R.id.tvTopName)

        val tvBottomName: TextView =
            itemView.findViewById(R.id.tvBottomName)

        val tvDressName: TextView =
            itemView.findViewById(R.id.tvDressName)

        val tvShoesName: TextView =
            itemView.findViewById(R.id.tvShoesName)

        val tvOuterwearName: TextView =
            itemView.findViewById(R.id.tvOuterwearName)

        val btnDeleteOutfit: Button =
            itemView.findViewById(R.id.btnDeleteOutfit)
    }

    // ---------------------------------------------------------
    // CREATE VIEW HOLDER
    // ---------------------------------------------------------

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): OutfitViewHolder {

        val view =
            LayoutInflater.from(parent.context)
                .inflate(
                    R.layout.item_saved_outfit,
                    parent,
                    false
                )

        return OutfitViewHolder(view)
    }

    // ---------------------------------------------------------
    // BIND OUTFIT
    // ---------------------------------------------------------

    override fun onBindViewHolder(
        holder: OutfitViewHolder,
        position: Int
    ) {

        val outfit = outfits[position]

        // -----------------------------------------------------
        // EVENT TITLE
        // -----------------------------------------------------

        holder.tvOutfitEvent.text =
            "${outfit.event.uppercase(Locale.getDefault())} OUTFIT"

        // -----------------------------------------------------
        // WEATHER
        // -----------------------------------------------------

        holder.tvOutfitWeather.text =
            "${"%.1f".format(outfit.temperature)}°F"

        // -----------------------------------------------------
        // DATE
        // -----------------------------------------------------

        holder.tvOutfitDate.text =
            SimpleDateFormat(
                "MMM dd, yyyy",
                Locale.getDefault()
            ).format(Date(outfit.createdAt))

        // -----------------------------------------------------
        // DRESS OR REGULAR OUTFIT
        // -----------------------------------------------------

        if (outfit.dressId != null) {

            holder.layoutRegularOutfit.visibility = View.GONE
            holder.layoutDressOutfit.visibility = View.VISIBLE

            bindClothing(
                outfit.dressId,
                holder.ivDress,
                holder.tvDressName
            )

        } else {

            holder.layoutRegularOutfit.visibility = View.VISIBLE
            holder.layoutDressOutfit.visibility = View.GONE

            bindClothing(
                outfit.topId,
                holder.ivTop,
                holder.tvTopName
            )

            bindClothing(
                outfit.bottomId,
                holder.ivBottom,
                holder.tvBottomName
            )
        }

        // -----------------------------------------------------
        // SHOES
        // -----------------------------------------------------

        bindClothing(
            outfit.shoesId,
            holder.ivShoes,
            holder.tvShoesName
        )

        // -----------------------------------------------------
        // OUTERWEAR
        // -----------------------------------------------------

        bindClothing(
            outfit.outerwearId,
            holder.ivOuterwear,
            holder.tvOuterwearName
        )

        // -----------------------------------------------------
        // DELETE BUTTON
        // -----------------------------------------------------

        holder.btnDeleteOutfit.setOnClickListener {

            onDeleteClick(outfit)
        }
    }

    // ---------------------------------------------------------
    // BIND CLOTHING IMAGE + NAME
    // ---------------------------------------------------------

    private fun bindClothing(
        clothingId: Long?,
        imageView: ImageView,
        textView: TextView
    ) {

        // Reset recycled view state
        imageView.setImageDrawable(null)

        if (clothingId == null) {

            textView.text = "None"
            return
        }

        val clothing = clothingMap[clothingId]

        if (clothing == null) {

            textView.text = "Item deleted"
            return
        }

        textView.text = clothing.name

        val imageFile = File(clothing.imagePath)

        if (!imageFile.exists()) {
            return
        }

        val bitmap =
            BitmapFactory.decodeFile(imageFile.absolutePath)

        imageView.setImageBitmap(bitmap)
    }

    // ---------------------------------------------------------
    // ITEM COUNT
    // ---------------------------------------------------------

    override fun getItemCount(): Int = outfits.size

    // ---------------------------------------------------------
    // UPDATE DATA
    // ---------------------------------------------------------

    fun updateData(
        outfits: List<SavedOutfitEntity>,
        clothingItems: List<ClothingEntity>
    ) {

        this.outfits = outfits
        this.clothingItems = clothingItems

        clothingMap =
            clothingItems.associateBy { it.id }

        notifyDataSetChanged()
    }
}