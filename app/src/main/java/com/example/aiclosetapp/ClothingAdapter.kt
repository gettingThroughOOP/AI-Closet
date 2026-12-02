package com.example.aiclosetapp

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.ImageButton
import androidx.recyclerview.widget.RecyclerView
import coil.load

class ClothingAdapter(
    private var items: List<ClothingItem>,
    private val onItemClick: (ClothingItem) -> Unit = {},
    private val onDeleteClick: (ClothingItem) -> Unit
) : RecyclerView.Adapter<ClothingAdapter.ClothingViewHolder>() {

    class ClothingViewHolder(
        itemView: View
    ) : RecyclerView.ViewHolder(itemView) {

        val name: TextView =
            itemView.findViewById(R.id.tvClothingName)

        val category: TextView =
            itemView.findViewById(R.id.tvClothingCategory)

        val image: ImageView =
            itemView.findViewById(R.id.ivClothingImage)

        val btnDelete: ImageButton =
            itemView.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): ClothingViewHolder {

        val view =
            LayoutInflater.from(parent.context)
                .inflate(
                    R.layout.item_clothing,
                    parent,
                    false
                )

        return ClothingViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: ClothingViewHolder,
        position: Int
    ) {
        val item = items[position]

        holder.name.text = item.name
        holder.category.text = item.category

        val imageUri = item.imageUri

        if (!imageUri.isNullOrBlank()) {

            holder.image.load(Uri.parse(imageUri)) {
                crossfade(true)
            }

        } else if (item.drawableResId != null) {

            holder.image.setImageResource(
                item.drawableResId
            )

        } else {

            holder.image.setImageDrawable(null)
        }

        // Open clothing details
        holder.itemView.setOnClickListener {
            onItemClick(item)
        }

        // Delete clothing item
        holder.btnDelete.setOnClickListener {
            onDeleteClick(item)
        }
    }

    override fun getItemCount(): Int =
        items.size

    fun updateList(
        newItems: List<ClothingItem>
    ) {
        items = newItems

        notifyDataSetChanged()
    }
}